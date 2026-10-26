package lvf

import (
	"context"
	"database/sql"
	"embed"
	"encoding/json"
	"errors"
	_ "modernc.org/sqlite"
	"os"
	"path/filepath"
	"strings"
)

//go:embed migrations/*.sql
var migrations embed.FS

type Track struct {
	ID       string `json:"id"`
	Kind     string `json:"kind"`
	Codec    string `json:"codec,omitempty"`
	Language string `json:"language,omitempty"`
	Title    string `json:"title,omitempty"`
	File     string `json:"-"`
}
type Metadata struct {
	Container  string  `json:"container"`
	VideoCodec string  `json:"videoCodec"`
	AudioCodec string  `json:"audioCodec"`
	DurationMs int64   `json:"durationMs"`
	Width      int     `json:"width"`
	Height     int     `json:"height"`
	Rotation   int     `json:"rotation"`
	Tracks     []Track `json:"tracks"`
}
type Asset struct {
	ID        string `json:"assetId"`
	SourceID  string `json:"sourceId"`
	Title     string `json:"title"`
	Size      int64  `json:"size"`
	Available bool   `json:"available"`
	Metadata
	PositionMs   int64  `json:"positionMs"`
	Completed    bool   `json:"completed"`
	Liked        bool   `json:"liked"`
	Favorite     bool   `json:"favorite"`
	Hidden       bool   `json:"hidden"`
	RelativePath string `json:"-"`
	Mtime        int64  `json:"-"`
}

// trackDisk keeps internal paths out of API responses.
type trackDisk struct {
	Track
	Path string `json:"path,omitempty"`
}
type metadataDisk struct {
	Metadata
	DiskTracks []trackDisk `json:"diskTracks"`
}

func encodeMetadata(m Metadata) string {
	d := metadataDisk{Metadata: m}
	for _, t := range m.Tracks {
		d.DiskTracks = append(d.DiskTracks, trackDisk{Track: t, Path: t.File})
	}
	b, _ := json.Marshal(d)
	return string(b)
}
func decodeMetadata(s string) Metadata {
	var d metadataDisk
	_ = json.Unmarshal([]byte(s), &d)
	d.Metadata.Tracks = []Track{}
	for _, t := range d.DiskTracks {
		t.Track.File = t.Path
		d.Metadata.Tracks = append(d.Metadata.Tracks, t.Track)
	}
	return d.Metadata
}
func OpenStore(path string) (*sql.DB, error) {
	if err := os.MkdirAll(filepath.Dir(path), 0700); err != nil {
		return nil, err
	}
	f, err := os.OpenFile(path, os.O_CREATE|os.O_RDWR, 0600)
	if err != nil {
		return nil, err
	}
	if err = f.Close(); err != nil {
		return nil, err
	}
	db, err := sql.Open("sqlite", path)
	if err != nil {
		return nil, err
	}
	db.SetMaxOpenConns(1)
	fail := func(e error) (*sql.DB, error) { db.Close(); return nil, e }
	if _, err = db.Exec("PRAGMA journal_mode=WAL; PRAGMA foreign_keys=ON; PRAGMA busy_timeout=5000;"); err != nil {
		return fail(err)
	}
	var version int
	if err = db.QueryRow("PRAGMA user_version").Scan(&version); err != nil {
		return fail(err)
	}
	if version > 1 {
		return fail(errors.New("database schema is newer than this server"))
	}
	if version < 1 {
		b, _ := migrations.ReadFile("migrations/001_init.sql")
		tx, e := db.Begin()
		if e != nil {
			return fail(e)
		}
		if _, e = tx.Exec(string(b)); e == nil {
			_, e = tx.Exec("PRAGMA user_version=1")
		}
		if e != nil {
			tx.Rollback()
			return fail(e)
		}
		if e = tx.Commit(); e != nil {
			return fail(e)
		}
	}
	return db, nil
}

const assetSelect = `SELECT a.id,a.source_id,a.relative_path,a.size,a.mtime,a.metadata,a.available,COALESCE(s.position_ms,0),COALESCE(s.completed,0),COALESCE(s.liked,0),COALESCE(s.favorite,0),COALESCE(s.hidden,0) FROM assets a LEFT JOIN state s ON s.asset_id=a.id `

type rowScanner interface{ Scan(...any) error }

func readAsset(row rowScanner) (Asset, error) {
	var a Asset
	var metadata string
	err := row.Scan(&a.ID, &a.SourceID, &a.RelativePath, &a.Size, &a.Mtime, &metadata, &a.Available, &a.PositionMs, &a.Completed, &a.Liked, &a.Favorite, &a.Hidden)
	a.Metadata = decodeMetadata(metadata)
	a.Title = strings.TrimSuffix(filepath.Base(a.RelativePath), filepath.Ext(a.RelativePath))
	return a, err
}
func (s *Server) asset(ctx context.Context, id string) (Asset, error) {
	return readAsset(s.db.QueryRowContext(ctx, assetSelect+"WHERE a.id=?", id))
}
func (s *Server) registerSources() error {
	// Removed sources are disabled without touching source files or user state.
	tx, err := s.db.Begin()
	if err != nil {
		return err
	}
	defer tx.Rollback()
	if _, err = tx.Exec("UPDATE sources SET status='disabled'"); err != nil {
		return err
	}
	for _, src := range s.cfg.Sources {
		var oldRoot string
		err = tx.QueryRow("SELECT root FROM sources WHERE id=?", src.ID).Scan(&oldRoot)
		if err == nil && oldRoot != src.Root {
			return errors.New("source root changed: use a new source id")
		}
		if err != nil && err != sql.ErrNoRows {
			return err
		}
		_, err = tx.Exec(`INSERT INTO sources(id,name,root) VALUES(?,?,?) ON CONFLICT(id) DO UPDATE SET name=excluded.name,status='pending'`, src.ID, src.Name, src.Root)
		if err != nil {
			return err
		}
	}
	return tx.Commit()
}
