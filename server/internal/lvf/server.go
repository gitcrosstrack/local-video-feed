package lvf

import (
	"context"
	"crypto/rand"
	"crypto/sha256"
	"crypto/subtle"
	"database/sql"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"io"
	"mime"
	"net/http"
	"net/url"
	"os"
	"path/filepath"
	"runtime"
	"strconv"
	"strings"
	"sync"
	"sync/atomic"
	"time"
)

const Version = "0.1.0-dev"

type Server struct {
	rangeMu     sync.Mutex
	rangeTokens float64
	rangeAt     time.Time
	cfg         Config
	db          *sql.DB
	started     time.Time
	scanning    map[string]bool
	scanMu      sync.Mutex
	scanWG      sync.WaitGroup
	probeSlot   chan struct{}
	streams     chan struct{}
	active      atomic.Int64
	ctx         context.Context
	cancel      context.CancelFunc
}

func New(c Config) (*Server, error) {
	if err := c.Validate(); err != nil {
		return nil, err
	}
	db, err := OpenStore(c.Database)
	if err != nil {
		return nil, err
	}
	ctx, cancel := context.WithCancel(context.Background())
	s := &Server{cfg: c, db: db, started: time.Now(), scanning: map[string]bool{}, probeSlot: make(chan struct{}, 1), streams: make(chan struct{}, c.MaxStreams), ctx: ctx, cancel: cancel}
	if err = s.registerSources(); err != nil {
		cancel()
		db.Close()
		return nil, err
	}
	return s, nil
}
func (s *Server) Start() {
	for _, src := range s.cfg.Sources {
		s.StartScan(s.ctx, src.ID)
	}
	s.scanWG.Add(1)
	go func() {
		defer s.scanWG.Done()
		checkpoint := time.NewTicker(5 * time.Minute)
		defer checkpoint.Stop()
		var tick <-chan time.Time
		if s.cfg.ScanIntervalSeconds > 0 {
			t := time.NewTicker(time.Duration(s.cfg.ScanIntervalSeconds) * time.Second)
			tick = t.C
			defer t.Stop()
		}
		for {
			select {
			case <-s.ctx.Done():
				return
			case <-checkpoint.C:
				s.db.ExecContext(s.ctx, "PRAGMA wal_checkpoint(PASSIVE)")
			case <-tick:
				for _, src := range s.cfg.Sources {
					s.StartScan(s.ctx, src.ID)
				}
			}
		}
	}()
}
func (s *Server) Close() error { s.cancel(); s.scanWG.Wait(); return s.db.Close() }
func (s *Server) Handler() http.Handler {
	mux := http.NewServeMux()
	mux.HandleFunc("GET /api/v1/health", s.health)
	mux.HandleFunc("GET /api/v1/sources", s.sources)
	mux.HandleFunc("POST /api/v1/sources/{id}/scan", s.triggerScan)
	mux.HandleFunc("GET /api/v1/feed", s.feed)
	mux.HandleFunc("GET /api/v1/assets/{id}", s.detail)
	mux.HandleFunc("GET /api/v1/assets/{id}/stream", s.stream)
	mux.HandleFunc("GET /api/v1/assets/{id}/subtitles/{trackId}", s.subtitle)
	for _, field := range []string{"progress", "like", "favorite", "hidden"} {
		mux.HandleFunc("PUT /api/v1/assets/{id}/"+field, s.update)
	}
	mux.HandleFunc("PUT /api/v1/segments/{id}/exposure", s.exposure)
	mux.HandleFunc("GET /api/v1/favorites", s.collection)
	mux.HandleFunc("GET /api/v1/history", s.collection)
	mux.HandleFunc("GET /api/v1/hidden", s.collection)
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("X-Content-Type-Options", "nosniff")
		if r.Method != "GET" && r.Method != "HEAD" {
			if origin := r.Header.Get("Origin"); origin != "" {
				u, e := url.Parse(origin)
				scheme := "http"
				if r.TLS != nil {
					scheme = "https"
				}
				if e != nil || u.Scheme != scheme || u.Host != r.Host || u.Path != "" || u.User != nil {
					problem(w, 403, "origin_rejected")
					return
				}
			}
		}
		if s.cfg.TokenHash != "" {
			auth := r.Header.Get("Authorization")
			credential := strings.TrimPrefix(auth, "Bearer ")
			valid := strings.HasPrefix(auth, "Bearer ")
			if user, password, ok := r.BasicAuth(); ok && user == "lvf" {
				credential = password
				valid = true
			}
			digest := sha256.Sum256([]byte(credential))
			expected, _ := hex.DecodeString(s.cfg.TokenHash)
			if !valid || subtle.ConstantTimeCompare(digest[:], expected) != 1 {
				w.Header().Set("WWW-Authenticate", `Basic realm="Local Video Feed"`)
				problem(w, 401, "unauthorized")
				return
			}
		}
		mux.ServeHTTP(w, r)
	})
}
func respond(w http.ResponseWriter, status int, value any) {
	w.Header().Set("Content-Type", "application/json")
	w.Header().Set("Cache-Control", "no-store")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(value)
}
func problem(w http.ResponseWriter, status int, code string) {
	respond(w, status, map[string]string{"error": code})
}
func (s *Server) health(w http.ResponseWriter, r *http.Request) {
	var count int
	if s.db.QueryRowContext(r.Context(), "SELECT count(*) FROM assets WHERE available=1").Scan(&count) != nil {
		problem(w, 503, "database_unavailable")
		return
	}
	s.scanMu.Lock()
	pending := len(s.scanning)
	s.scanMu.Unlock()
	respond(w, 200, map[string]any{"version": Version, "architecture": runtime.GOARCH, "startedAt": s.started.UTC().Format(time.RFC3339), "indexedAssets": count, "pendingScans": pending, "activeStreams": s.active.Load()})
}
func (s *Server) sources(w http.ResponseWriter, r *http.Request) {
	rows, err := s.db.QueryContext(r.Context(), "SELECT id,name,status,last_scan_at,error FROM sources WHERE status<>'disabled' ORDER BY id")
	if err != nil {
		problem(w, 500, "database_error")
		return
	}
	defer rows.Close()
	items := []map[string]any{}
	for rows.Next() {
		var id, name, status, last, summary string
		if rows.Scan(&id, &name, &status, &last, &summary) != nil {
			problem(w, 500, "database_error")
			return
		}
		items = append(items, map[string]any{"id": id, "name": name, "readOnly": true, "status": status, "lastScanAt": last, "error": summary})
	}
	if rows.Err() != nil {
		problem(w, 500, "database_error")
		return
	}
	respond(w, 200, map[string]any{"items": items})
}
func (s *Server) triggerScan(w http.ResponseWriter, r *http.Request) {
	id := r.PathValue("id")
	if _, ok := s.source(id); !ok {
		problem(w, 404, "source_not_found")
		return
	}
	status := "queued"
	if !s.StartScan(s.ctx, id) {
		status = "already_scanning"
	}
	respond(w, 202, map[string]string{"status": status})
}
func (s *Server) detail(w http.ResponseWriter, r *http.Request) {
	a, e := s.asset(r.Context(), r.PathValue("id"))
	if e != nil {
		problem(w, 404, "asset_not_found")
		return
	}
	respond(w, 200, a)
}
func (s *Server) serveFile(w http.ResponseWriter, r *http.Request, f *os.File) {
	defer f.Close()
	if r.Header.Get("Range") != "" && !s.allowRange() {
		w.Header().Set("Retry-After", "1")
		problem(w, 429, "range_rate_limit")
		return
	}
	select {
	case s.streams <- struct{}{}:
		defer func() { <-s.streams }()
	default:
		problem(w, 503, "stream_limit")
		return
	}
	s.active.Add(1)
	defer s.active.Add(-1)
	info, e := f.Stat()
	if e != nil {
		problem(w, 503, "source_unavailable")
		return
	}
	w.Header().Set("Accept-Ranges", "bytes")
	w.Header().Set("ETag", fmt.Sprintf(`"%x-%x"`, info.Size(), info.ModTime().UnixNano()))
	w.Header().Set("Cache-Control", "private, no-cache")
	if r.Method != "HEAD" && r.Header.Get("Range") != "" && !validRange(r.Header.Get("Range"), info.Size()) {
		w.Header().Set("Content-Range", fmt.Sprintf("bytes */%d", info.Size()))
		problem(w, 416, "invalid_range")
		return
	}
	content := mime.TypeByExtension(filepath.Ext(info.Name()))
	if content == "" {
		content = "application/octet-stream"
	}
	w.Header().Set("Content-Type", content)
	http.ServeContent(w, r, info.Name(), info.ModTime(), f)
}
func validRange(value string, size int64) bool {
	if !strings.HasPrefix(value, "bytes=") || strings.Contains(value, ",") {
		return false
	}
	start, end, ok := strings.Cut(strings.TrimPrefix(value, "bytes="), "-")
	if !ok {
		return false
	}
	if start == "" {
		n, e := strconv.ParseInt(end, 10, 64)
		return e == nil && n > 0 && size > 0
	}
	a, e := strconv.ParseInt(start, 10, 64)
	if e != nil || a < 0 || a >= size {
		return false
	}
	if end == "" {
		return true
	}
	b, e := strconv.ParseInt(end, 10, 64)
	return e == nil && b >= a
}
func (s *Server) stream(w http.ResponseWriter, r *http.Request) {
	a, e := s.asset(r.Context(), r.PathValue("id"))
	if e != nil {
		problem(w, 404, "asset_not_found")
		return
	}
	src, ok := s.source(a.SourceID)
	if !ok || !a.Available {
		problem(w, 404, "media_unavailable")
		return
	}
	f, e := secureOpen(src.Root, a.RelativePath)
	if e != nil {
		problem(w, 404, "media_unavailable")
		return
	}
	s.serveFile(w, r, f)
}
func (s *Server) subtitle(w http.ResponseWriter, r *http.Request) {
	a, e := s.asset(r.Context(), r.PathValue("id"))
	if e != nil {
		problem(w, 404, "asset_not_found")
		return
	}
	src, ok := s.source(a.SourceID)
	if !ok || !a.Available {
		problem(w, 404, "media_unavailable")
		return
	}
	for _, t := range a.Tracks {
		if t.ID == r.PathValue("trackId") && t.Kind == "external" {
			f, e := secureOpen(src.Root, t.File)
			if e != nil {
				problem(w, 404, "subtitle_unavailable")
				return
			}
			s.serveFile(w, r, f)
			return
		}
	}
	problem(w, 404, "subtitle_not_found")
}
func decodeBody(w http.ResponseWriter, r *http.Request, value any) bool {
	r.Body = http.MaxBytesReader(w, r.Body, 4096)
	d := json.NewDecoder(r.Body)
	d.DisallowUnknownFields()
	if d.Decode(value) != nil {
		problem(w, 400, "invalid_body")
		return false
	}
	if d.Decode(new(any)) != io.EOF {
		problem(w, 400, "invalid_body")
		return false
	}
	return true
}
func (s *Server) update(w http.ResponseWriter, r *http.Request) {
	a, e := s.asset(r.Context(), r.PathValue("id"))
	if e != nil {
		problem(w, 404, "asset_not_found")
		return
	}
	field := r.URL.Path[strings.LastIndex(r.URL.Path, "/")+1:]
	if field == "progress" {
		var b struct {
			PositionMs *int64 `json:"positionMs"`
			Completed  *bool  `json:"completed"`
		}
		if !decodeBody(w, r, &b) {
			return
		}
		if b.PositionMs == nil || *b.PositionMs < 0 || (a.DurationMs > 0 && *b.PositionMs > a.DurationMs) {
			problem(w, 400, "invalid_position")
			return
		}
		completed := false
		if b.Completed != nil {
			completed = *b.Completed
		}
		_, e = s.db.ExecContext(r.Context(), `INSERT INTO state(asset_id,position_ms,completed,last_played_at,updated_at) VALUES(?,?,?,?,?) ON CONFLICT(asset_id) DO UPDATE SET position_ms=excluded.position_ms,completed=excluded.completed,last_played_at=excluded.last_played_at,updated_at=excluded.updated_at`, a.ID, *b.PositionMs, completed, now(), now())
	} else {
		var b struct {
			Value *bool `json:"value"`
		}
		if !decodeBody(w, r, &b) {
			return
		}
		if b.Value == nil {
			problem(w, 400, "missing_value")
			return
		}
		columns := map[string]string{"like": "liked", "favorite": "favorite", "hidden": "hidden"}
		column := columns[field]
		if column == "" {
			problem(w, 404, "not_found")
			return
		}
		_, e = s.db.ExecContext(r.Context(), "INSERT INTO state(asset_id,"+column+",updated_at) VALUES(?,?,?) ON CONFLICT(asset_id) DO UPDATE SET "+column+"=excluded."+column+",updated_at=excluded.updated_at", a.ID, *b.Value, now())
	}
	if e != nil {
		problem(w, 503, "state_not_saved")
		return
	}
	respond(w, 200, map[string]bool{"saved": true})
}
func pageParams(r *http.Request) (int, int, bool) {
	limit, offset := 25, 0
	var e error
	if q := r.URL.Query().Get("limit"); q != "" {
		limit, e = strconv.Atoi(q)
		if e != nil {
			return 0, 0, false
		}
	}
	if q := r.URL.Query().Get("offset"); q != "" {
		offset, e = strconv.Atoi(q)
		if e != nil {
			return 0, 0, false
		}
	}
	return limit, offset, limit > 0 && limit <= 100 && offset >= 0 && offset <= 1000000
}
func (s *Server) collection(w http.ResponseWriter, r *http.Request) {
	limit, offset, ok := pageParams(r)
	if !ok {
		problem(w, 400, "invalid_pagination")
		return
	}
	condition, order := "s.favorite=1", "s.updated_at DESC,a.id"
	if strings.HasSuffix(r.URL.Path, "history") {
		condition = "s.last_played_at<>''"
		order = "s.last_played_at DESC,a.id"
	} else if strings.HasSuffix(r.URL.Path, "hidden") {
		condition = "s.hidden=1"
	}
	rows, e := s.db.QueryContext(r.Context(), assetSelect+"WHERE "+condition+" ORDER BY "+order+" LIMIT ? OFFSET ?", limit+1, offset)
	if e != nil {
		problem(w, 500, "database_error")
		return
	}
	defer rows.Close()
	items := []Asset{}
	for rows.Next() {
		a, e := readAsset(rows)
		if e != nil {
			problem(w, 500, "database_error")
			return
		}
		items = append(items, a)
	}
	if rows.Err() != nil {
		problem(w, 500, "database_error")
		return
	}
	next := 0
	if len(items) > limit {
		items = items[:limit]
		next = offset + limit
	}
	respond(w, 200, map[string]any{"items": items, "nextOffset": next})
}

type FeedItem struct {
	SegmentID  string `json:"segmentId"`
	AssetID    string `json:"assetId"`
	Title      string `json:"title"`
	StartMs    int64  `json:"startMs"`
	EndMs      int64  `json:"endMs"`
	DurationMs int64  `json:"durationMs"`
	StreamURL  string `json:"streamUrl"`
	Liked      bool   `json:"liked"`
	Favorite   bool   `json:"favorite"`
	PositionMs int64  `json:"positionMs"`
}

func (s *Server) newFeed(ctx context.Context) (string, error) {
	b := make([]byte, 16)
	if _, e := rand.Read(b); e != nil {
		return "", e
	}
	id := hex.EncodeToString(b)
	tx, e := s.db.BeginTx(ctx, nil)
	if e != nil {
		return "", e
	}
	defer tx.Rollback()
	if _, e = tx.ExecContext(ctx, "DELETE FROM feed_sessions WHERE created_at<? OR id IN (SELECT id FROM feed_sessions ORDER BY created_at DESC LIMIT -1 OFFSET 31)", time.Now().Add(-24*time.Hour).UTC().Format(time.RFC3339Nano)); e != nil {
		return "", e
	}
	if _, e = tx.ExecContext(ctx, "INSERT INTO feed_sessions VALUES(?,?)", id, now()); e != nil {
		return "", e
	}
	// Sample across each entire video, rather than always starting at segment zero.
	// At most three segments per video keeps a long recording from dominating a session.
	rows, e := tx.QueryContext(ctx, `WITH candidates AS (
 SELECT g.id,a.id AS asset_id,g.start_ms,g.end_ms,ROW_NUMBER() OVER(PARTITION BY a.id ORDER BY random()) AS rank
 FROM segments g JOIN assets a ON a.id=g.asset_id JOIN sources src ON src.id=a.source_id LEFT JOIN state st ON st.asset_id=a.id
 WHERE a.available=1 AND src.status IN ('ready','degraded','scanning') AND COALESCE(st.hidden,0)=0
 AND NOT EXISTS(SELECT 1 FROM exposures x WHERE x.segment_id=g.id AND x.completed_at>?)
 ) SELECT id,asset_id,start_ms,end_ms FROM candidates WHERE rank<=3 ORDER BY rank,random() LIMIT 10000`, time.Now().Add(-24*time.Hour).UTC().Format(time.RFC3339Nano))
	if e != nil {
		return "", e
	}
	candidates := []feedCandidate{}
	for rows.Next() {
		var c feedCandidate
		if e = rows.Scan(&c.segment, &c.asset, &c.start, &c.end); e != nil {
			rows.Close()
			return "", e
		}
		candidates = append(candidates, c)
	}
	e = rows.Err()
	rows.Close()
	if e != nil {
		return "", e
	}
	ordered := scatterFeed(candidates, b)
	insert, e := tx.PrepareContext(ctx, "INSERT INTO feed_entries(session_id,position,segment_id,asset_id,start_ms,end_ms) VALUES(?,?,?,?,?,?)")
	if e != nil {
		return "", e
	}
	defer insert.Close()
	for i, c := range ordered {
		if _, e = insert.ExecContext(ctx, id, i+1, c.segment, c.asset, c.start, c.end); e != nil {
			return "", e
		}
	}
	return id, tx.Commit()
}
func (s *Server) feed(w http.ResponseWriter, r *http.Request) {
	limit, _, ok := pageParams(r)
	if !ok {
		problem(w, 400, "invalid_pagination")
		return
	}
	session := ""
	position := 0
	if cursor := r.URL.Query().Get("cursor"); cursor != "" {
		b, e := base64.RawURLEncoding.DecodeString(cursor)
		if e != nil {
			problem(w, 400, "invalid_cursor")
			return
		}
		parts := strings.Split(string(b), ":")
		if len(parts) != 2 || len(parts[0]) != 32 {
			problem(w, 400, "invalid_cursor")
			return
		}
		position, e = strconv.Atoi(parts[1])
		if e != nil || position < 0 || position > 10000 {
			problem(w, 400, "invalid_cursor")
			return
		}
		session = parts[0]
		var created string
		if s.db.QueryRowContext(r.Context(), "SELECT created_at FROM feed_sessions WHERE id=? AND created_at>?", session, time.Now().Add(-24*time.Hour).UTC().Format(time.RFC3339Nano)).Scan(&created) != nil {
			problem(w, 410, "cursor_expired")
			return
		}
	} else {
		var e error
		session, e = s.newFeed(r.Context())
		if e != nil {
			problem(w, 500, "database_error")
			return
		}
	}
	rows, e := s.db.QueryContext(r.Context(), `SELECT f.position,f.segment_id,a.id,a.relative_path,f.start_ms,f.end_ms,a.duration_ms,COALESCE(st.liked,0),COALESCE(st.favorite,0),COALESCE(st.position_ms,0)
 FROM feed_entries f JOIN assets a ON a.id=f.asset_id JOIN sources src ON src.id=a.source_id LEFT JOIN state st ON st.asset_id=a.id
 WHERE f.session_id=? AND f.position>? AND a.available=1 AND src.status IN ('ready','degraded','scanning') AND COALESCE(st.hidden,0)=0 AND f.end_ms<=a.duration_ms ORDER BY f.position LIMIT ?`, session, position, limit+1)
	if e != nil {
		problem(w, 500, "database_error")
		return
	}
	defer rows.Close()
	items := []FeedItem{}
	last := position
	more := false
	for rows.Next() {
		var i FeedItem
		var pos int
		var path string
		if rows.Scan(&pos, &i.SegmentID, &i.AssetID, &path, &i.StartMs, &i.EndMs, &i.DurationMs, &i.Liked, &i.Favorite, &i.PositionMs) != nil {
			problem(w, 500, "database_error")
			return
		}
		if len(items) == limit {
			more = true
			break
		}
		last = pos
		i.Title = strings.TrimSuffix(filepath.Base(path), filepath.Ext(path))
		i.StreamURL = "/api/v1/assets/" + i.AssetID + "/stream"
		items = append(items, i)
	}
	if rows.Err() != nil {
		problem(w, 500, "database_error")
		return
	}
	cursor := ""
	if more {
		cursor = base64.RawURLEncoding.EncodeToString([]byte(fmt.Sprintf("%s:%d", session, last)))
	}
	respond(w, 200, map[string]any{"items": items, "nextCursor": cursor})
}
func (s *Server) exposure(w http.ResponseWriter, r *http.Request) {
	var b struct {
		Completed bool `json:"completed"`
	}
	if !decodeBody(w, r, &b) {
		return
	}
	if !b.Completed {
		problem(w, 400, "completion_required")
		return
	}
	var id string
	e := s.db.QueryRowContext(r.Context(), "SELECT id FROM segments WHERE id=?", r.PathValue("id")).Scan(&id)
	if e == sql.ErrNoRows {
		problem(w, 404, "segment_not_found")
		return
	}
	if e == nil {
		_, e = s.db.ExecContext(r.Context(), "INSERT INTO exposures VALUES(?,?) ON CONFLICT(segment_id) DO UPDATE SET completed_at=excluded.completed_at", id, now())
	}
	if e != nil {
		problem(w, 503, "state_not_saved")
		return
	}
	respond(w, 200, map[string]bool{"saved": true})
}

func (s *Server) allowRange() bool {
	s.rangeMu.Lock()
	defer s.rangeMu.Unlock()
	t := time.Now()
	if s.rangeAt.IsZero() {
		s.rangeTokens = 120
	} else {
		s.rangeTokens = min(120, s.rangeTokens+t.Sub(s.rangeAt).Seconds()*8)
	}
	s.rangeAt = t
	if s.rangeTokens < 1 {
		return false
	}
	s.rangeTokens--
	return true
}
