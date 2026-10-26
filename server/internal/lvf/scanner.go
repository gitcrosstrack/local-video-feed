package lvf

import (
	"bytes"
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"io/fs"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strconv"
	"strings"
	"time"
)

var videoExtensions = map[string]bool{".mp4": true, ".mkv": true, ".avi": true, ".mov": true, ".webm": true, ".m4v": true, ".ts": true, ".mpeg": true, ".mpg": true, ".wmv": true, ".flv": true}

func probeFile(ctx context.Context, command string, f *os.File) (Metadata, error) {
	var m Metadata
	m.Tracks = []Track{}
	ctx, cancel := context.WithTimeout(ctx, 30*time.Second)
	defer cancel()
	fdPath := "/proc/self/fd/3"
	if runtime.GOOS == "darwin" {
		fdPath = "/dev/fd/3"
	}
	cmd := exec.CommandContext(ctx, command, "-v", "error", "-show_format", "-show_streams", "-of", "json", fdPath)
	cmd.ExtraFiles = []*os.File{f}
	output := &probeBuffer{}
	cmd.Stdout = output
	cmd.Stderr = io.Discard
	err := cmd.Run()
	b := output.Bytes()
	if err != nil {
		return m, errors.New("probe_failed")
	}

	var p struct {
		Format struct {
			Duration string `json:"duration"`
			Name     string `json:"format_name"`
		} `json:"format"`
		Streams []struct {
			Index    int               `json:"index"`
			Type     string            `json:"codec_type"`
			Codec    string            `json:"codec_name"`
			Width    int               `json:"width"`
			Height   int               `json:"height"`
			Tags     map[string]string `json:"tags"`
			SideData []struct {
				Rotation int `json:"rotation"`
			} `json:"side_data_list"`
		} `json:"streams"`
	}
	if json.Unmarshal(b, &p) != nil {
		return m, errors.New("probe_failed")
	}
	seconds, _ := strconv.ParseFloat(p.Format.Duration, 64)
	if seconds > 0 && seconds < 315576000 {
		m.DurationMs = int64(seconds * 1000)
	}
	m.Container = p.Format.Name
	for _, t := range p.Streams {
		if t.Type == "video" && m.VideoCodec == "" {
			m.VideoCodec = t.Codec
			m.Width = t.Width
			m.Height = t.Height
			if len(t.SideData) > 0 {
				m.Rotation = t.SideData[0].Rotation
			}
		}
		if t.Type == "audio" && m.AudioCodec == "" {
			m.AudioCodec = t.Codec
		}
		if t.Type == "audio" || t.Type == "subtitle" {
			m.Tracks = append(m.Tracks, Track{ID: fmt.Sprint(t.Index), Kind: t.Type, Codec: t.Codec, Language: t.Tags["language"], Title: t.Tags["title"]})
		}
	}
	return m, nil
}

// secureOpen uses a rooted descriptor so symlink replacement cannot escape the root.
// Symlinks are disabled even when they resolve inside the configured source.
func secureOpen(root, relative string) (*os.File, error) {
	if !filepath.IsLocal(relative) {
		return nil, fs.ErrPermission
	}
	r, err := os.OpenRoot(root)
	if err != nil {
		return nil, err
	}
	defer r.Close()
	path := ""
	for _, part := range strings.Split(relative, string(filepath.Separator)) {
		path = filepath.Join(path, part)
		info, e := r.Lstat(path)
		if e != nil {
			return nil, e
		}
		if info.Mode()&os.ModeSymlink != 0 {
			return nil, fs.ErrPermission
		}
	}
	f, err := r.OpenFile(relative, rootedReadFlags, 0)
	if err != nil {
		return nil, err
	}
	info, err := f.Stat()
	if err != nil || !info.Mode().IsRegular() {
		f.Close()
		return nil, fs.ErrPermission
	}
	return f, nil
}
func (s *Server) source(id string) (SourceConfig, bool) {
	for _, src := range s.cfg.Sources {
		if src.ID == id {
			return src, true
		}
	}
	return SourceConfig{}, false
}
func (s *Server) StartScan(ctx context.Context, id string) bool {
	s.scanMu.Lock()
	if s.scanning[id] {
		s.scanMu.Unlock()
		return false
	}
	s.scanning[id] = true
	s.scanMu.Unlock()
	s.scanWG.Add(1)
	go func() {
		defer s.scanWG.Done()
		defer func() { s.scanMu.Lock(); delete(s.scanning, id); s.scanMu.Unlock() }()
		s.scan(ctx, id)
	}()
	return true
}
func (s *Server) scan(ctx context.Context, id string) {
	// A single worker bounds probe pressure on ARMv7 devices.
	select {
	case s.probeSlot <- struct{}{}:
	case <-ctx.Done():
		return
	}
	defer func() { <-s.probeSlot }()
	src, ok := s.source(id)
	if !ok {
		return
	}
	s.db.ExecContext(ctx, "UPDATE sources SET status='scanning',error='' WHERE id=?", id)
	generation := now()
	rootInfo, err := os.Stat(src.Root)
	if err != nil || !rootInfo.IsDir() {
		s.scanFailed(id, "source_unavailable")
		return
	}
	root, err := os.OpenRoot(src.Root)
	if err != nil {
		s.scanFailed(id, "source_unavailable")
		return
	}
	defer root.Close()
	failed := 0
	err = walkBatched(ctx, root, ".", func(path string, d fs.DirEntry, walkErr error) error {
		if walkErr != nil {
			return walkErr
		}
		if err := ctx.Err(); err != nil {
			return err
		}
		if d.IsDir() || d.Type()&os.ModeSymlink != 0 {
			return nil
		}
		if !videoExtensions[strings.ToLower(filepath.Ext(path))] {
			return nil
		}
		f, e := secureOpen(src.Root, path)
		if e != nil {
			return e
		}
		before, e := f.Stat()
		f.Close()
		if e != nil {
			return e
		}
		assetID := stableID("asset_", id+"\x00"+path)
		var size, mtime int64
		var existing string
		e = s.db.QueryRowContext(ctx, "SELECT size,mtime,metadata FROM assets WHERE id=?", assetID).Scan(&size, &mtime, &existing)
		// Retry unknown-duration probes and recheck sidecars even for unchanged video.
		var m Metadata
		if e == nil && size == before.Size() && mtime == before.ModTime().UnixNano() && decodeMetadata(existing).DurationMs > 0 {
			m = decodeMetadata(existing)
			keep := m.Tracks[:0]
			for _, t := range m.Tracks {
				if t.Kind != "external" {
					keep = append(keep, t)
				}
			}
			m.Tracks = keep
		} else {
			// Probe via the already rooted directory. Revalidate source identity and stat before commit.
			f, e = secureOpen(src.Root, path)
			if e != nil {
				return e
			}
			m, e = probeFile(ctx, s.cfg.FFprobe, f)
			f.Close()
			if e != nil {
				failed++
			}
		}
		entries, e := root.Open(filepath.Dir(path))
		if e != nil {
			return e
		}
		base := strings.TrimSuffix(filepath.Base(path), filepath.Ext(path))
		for {
			siblings, readErr := entries.ReadDir(128)
			for _, sub := range siblings {
				ext := strings.ToLower(filepath.Ext(sub.Name()))
				stem := strings.TrimSuffix(sub.Name(), filepath.Ext(sub.Name()))
				if !sub.IsDir() && sub.Type()&os.ModeSymlink == 0 && (ext == ".srt" || ext == ".ass" || ext == ".ssa" || ext == ".vtt") && (stem == base || strings.HasPrefix(stem, base+".")) {
					rel := filepath.Join(filepath.Dir(path), sub.Name())
					m.Tracks = append(m.Tracks, Track{ID: stableID("sub_", rel), Kind: "external", Codec: strings.TrimPrefix(ext, "."), Language: strings.TrimPrefix(strings.TrimPrefix(stem, base), "."), File: rel})
				}
			}
			if readErr == io.EOF {
				break
			}
			if readErr != nil {
				entries.Close()
				return readErr
			}
		}
		entries.Close()

		f, e = secureOpen(src.Root, path)
		if e != nil {
			return e
		}
		after, e := f.Stat()
		f.Close()
		if e != nil {
			return e
		}
		if !os.SameFile(before, after) || before.Size() != after.Size() || !before.ModTime().Equal(after.ModTime()) {
			// Preserve previous availability, but do not prune an asset changing during scan.
			_, e = s.db.ExecContext(ctx, "UPDATE assets SET seen=?,available=0 WHERE id=?", generation, assetID)
			return e
		}
		tx, e := s.db.BeginTx(ctx, nil)
		if e != nil {
			return e
		}
		defer tx.Rollback()
		_, e = tx.ExecContext(ctx, `INSERT INTO assets(id,source_id,relative_path,size,mtime,duration_ms,metadata,available,seen,indexed_at) VALUES(?,?,?,?,?,?,?,1,?,?) ON CONFLICT(id) DO UPDATE SET size=excluded.size,mtime=excluded.mtime,duration_ms=excluded.duration_ms,metadata=excluded.metadata,available=1,seen=excluded.seen,indexed_at=excluded.indexed_at`, assetID, id, path, after.Size(), after.ModTime().UnixNano(), m.DurationMs, encodeMetadata(m), generation, now())
		if e != nil {
			return e
		}
		if _, e = tx.ExecContext(ctx, "DELETE FROM segments WHERE asset_id=?", assetID); e != nil {
			return e
		}
		for i, start := 0, int64(0); start < m.DurationMs; i, start = i+1, start+s.cfg.SegmentDurationMs {
			end := min(m.DurationMs, start+s.cfg.SegmentDurationMs)
			sid := stableID("seg_", fmt.Sprintf("%s:%d:%d", assetID, start, end))
			if _, e = tx.ExecContext(ctx, "INSERT INTO segments VALUES(?,?,?,?,?)", sid, assetID, i, start, end); e != nil {
				return e
			}
		}
		return tx.Commit()
	})
	finalRoot, e := os.Stat(src.Root)
	if err != nil || e != nil || !os.SameFile(rootInfo, finalRoot) {
		s.scanFailed(id, "scan_incomplete")
		return
	}
	tx, err := s.db.BeginTx(ctx, nil)
	if err != nil {
		s.scanFailed(id, "database_error")
		return
	}
	defer tx.Rollback()
	if _, err = tx.ExecContext(ctx, "UPDATE assets SET available=0 WHERE source_id=? AND seen<>?", id, generation); err == nil {
		status, summary := "ready", ""
		if failed > 0 {
			status = "degraded"
			summary = "probe_failed"
		}
		_, err = tx.ExecContext(ctx, "UPDATE sources SET status=?,last_scan_at=?,error=? WHERE id=?", status, now(), summary, id)
	}
	if err != nil {
		tx.Rollback()
		s.scanFailed(id, "database_error")
		return
	}
	if tx.Commit() != nil {
		s.scanFailed(id, "database_error")
	}
}
func (s *Server) scanFailed(id, summary string) {
	_, _ = s.db.Exec("UPDATE sources SET status='offline',error=? WHERE id=?", summary, id)
}

// Read directories in bounded batches, including on filesystems with millions of entries.
func walkBatched(ctx context.Context, root *os.Root, path string, visit fs.WalkDirFunc) error {
	if err := ctx.Err(); err != nil {
		return err
	}
	dir, err := root.Open(path)
	if err != nil {
		return err
	}
	defer dir.Close()
	for {
		entries, e := dir.ReadDir(128)
		for _, entry := range entries {
			if err := ctx.Err(); err != nil {
				return err
			}
			// USB/NAS roots often contain thumbnails, backups and deleted files.
			if strings.HasPrefix(entry.Name(), ".") {
				continue
			}
			if entry.IsDir() {
				switch strings.ToLower(entry.Name()) {
				case "$recycle.bin", "recycler", "recycled", "system volume information", "lost+found":
					continue
				}
			}
			child := filepath.Join(path, entry.Name())
			if entry.Type()&os.ModeSymlink != 0 {
				continue
			}
			if err := visit(child, entry, nil); err != nil {
				return err
			}
			if entry.IsDir() {
				if err := walkBatched(ctx, root, child, visit); err != nil {
					return err
				}
			}
		}
		if e == io.EOF {
			return nil
		}
		if e != nil {
			return e
		}
	}
}

type probeBuffer struct{ bytes.Buffer }

func (b *probeBuffer) Write(p []byte) (int, error) {
	if b.Len()+len(p) > 4<<20 {
		return 0, errors.New("probe_output_limit")
	}
	return b.Buffer.Write(p)
}
