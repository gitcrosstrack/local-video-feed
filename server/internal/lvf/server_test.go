package lvf

import (
	"bytes"
	"context"
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"testing"
	"time"
)

func testServer(t *testing.T) (*Server, string) {
	t.Helper()
	root := t.TempDir()
	s, e := New(Config{Listen: "127.0.0.1:8090", Database: filepath.Join(t.TempDir(), "catalog.db"), SegmentDurationMs: 300000, MaxStreams: 2, FFprobe: "missing-ffprobe", Sources: []SourceConfig{{ID: "test", Name: "Test", Root: root}}})
	if e != nil {
		t.Fatal(e)
	}
	t.Cleanup(func() { s.Close() })
	return s, root
}
func seed(t *testing.T, s *Server, root, name string, duration int64) string {
	t.Helper()
	if e := os.WriteFile(filepath.Join(root, name), []byte("0123456789"), 0600); e != nil {
		t.Fatal(e)
	}
	info, _ := os.Stat(filepath.Join(root, name))
	id := stableID("asset_", "test\x00"+name)
	_, e := s.db.Exec(`INSERT INTO assets VALUES(?,?,?,?,?,?,?,?,?,?)`, id, "test", name, 10, info.ModTime().UnixNano(), duration, encodeMetadata(Metadata{DurationMs: duration, Tracks: []Track{}}), true, "seed", now())
	if e != nil {
		t.Fatal(e)
	}
	for i, start := 0, int64(0); start < duration; i, start = i+1, start+300000 {
		end := min(duration, start+300000)
		_, e = s.db.Exec("INSERT INTO segments VALUES(?,?,?,?,?)", stableID("seg_", fmt.Sprintf("%s:%d:%d", id, start, end)), id, i, start, end)
		if e != nil {
			t.Fatal(e)
		}
	}
	s.db.Exec("UPDATE sources SET status='ready'")
	return id
}
func request(s *Server, method, path, body string) *httptest.ResponseRecorder {
	r := httptest.NewRequest(method, path, strings.NewReader(body))
	w := httptest.NewRecorder()
	s.Handler().ServeHTTP(w, r)
	return w
}
func TestRangeAndValidators(t *testing.T) {
	s, root := testServer(t)
	id := seed(t, s, root, "movie.mp4", 600001)
	path := "/api/v1/assets/" + id + "/stream"
	cases := []struct {
		method, rng        string
		status             int
		body, contentRange string
	}{
		{"GET", "", 200, "0123456789", ""}, {"HEAD", "", 200, "", ""}, {"GET", "bytes=2-5", 206, "2345", "bytes 2-5/10"}, {"GET", "bytes=6-", 206, "6789", "bytes 6-9/10"}, {"GET", "bytes=-3", 206, "789", "bytes 7-9/10"}, {"GET", "bytes=8-100", 206, "89", "bytes 8-9/10"}, {"GET", "bytes=10-", 416, "", "bytes */10"}, {"GET", "bytes=5-2", 416, "", "bytes */10"}, {"GET", "bytes=0-1,3-4", 416, "", "bytes */10"}, {"GET", "foo=1-2", 416, "", "bytes */10"}, {"GET", "bytes=-0", 416, "", "bytes */10"},
	}
	for _, c := range cases {
		t.Run(c.method+c.rng, func(t *testing.T) {
			r := httptest.NewRequest(c.method, path, nil)
			r.Header.Set("Range", c.rng)
			w := httptest.NewRecorder()
			s.Handler().ServeHTTP(w, r)
			if w.Code != c.status {
				t.Fatalf("status %d: %s", w.Code, w.Body)
			}
			if c.status < 400 && w.Body.String() != c.body {
				t.Fatalf("body %q", w.Body.String())
			}
			if w.Header().Get("Content-Range") != c.contentRange {
				t.Fatal(w.Header())
			}
			if w.Header().Get("Accept-Ranges") != "bytes" {
				t.Fatal("missing accept-ranges")
			}
			if c.method == "HEAD" && w.Header().Get("Content-Length") != "10" {
				t.Fatal(w.Header())
			}
		})
	}
	first := request(s, "GET", path, "")
	etag := first.Header().Get("ETag")
	if etag == "" || first.Header().Get("Last-Modified") == "" {
		t.Fatal("missing validators")
	}
	r := httptest.NewRequest("GET", path, nil)
	r.Header.Set("If-None-Match", etag)
	w := httptest.NewRecorder()
	s.Handler().ServeHTTP(w, r)
	if w.Code != 304 {
		t.Fatal(w.Code)
	}
	os.WriteFile(filepath.Join(root, "movie.mp4"), []byte("changed-length"), 0600)
	if request(s, "GET", path, "").Header().Get("ETag") == etag {
		t.Fatal("stale ETag")
	}
}
func TestLargeFileRange(t *testing.T) {
	s, root := testServer(t)
	id := seed(t, s, root, "large.mp4", 1000)
	f, e := os.OpenFile(filepath.Join(root, "large.mp4"), os.O_RDWR, 0600)
	if e != nil {
		t.Fatal(e)
	}
	size := int64(5) << 30
	if e = f.Truncate(size); e != nil {
		t.Fatal(e)
	}
	f.WriteAt([]byte("end"), size-3)
	f.Close()
	r := httptest.NewRequest("GET", "/api/v1/assets/"+id+"/stream", nil)
	r.Header.Set("Range", "bytes=-3")
	w := httptest.NewRecorder()
	s.Handler().ServeHTTP(w, r)
	if w.Code != 206 || w.Body.String() != "end" || w.Header().Get("Content-Range") != fmt.Sprintf("bytes %d-%d/%d", size-3, size-1, size) {
		t.Fatal(w.Code, w.Header(), w.Body)
	}
}
func TestPaths(t *testing.T) {
	s, root := testServer(t)
	id := seed(t, s, root, "safe.mp4", 1000)
	outside := t.TempDir()
	os.WriteFile(filepath.Join(outside, "secret.mp4"), []byte("secret"), 0600)
	for _, p := range []string{"../secret.mp4", "/etc/passwd", "a/../../x"} {
		if f, e := secureOpen(root, p); e == nil {
			f.Close()
			t.Fatalf("accepted %s", p)
		}
	}
	os.Symlink(outside, filepath.Join(root, "escape"))
	if f, e := secureOpen(root, "escape/secret.mp4"); e == nil {
		f.Close()
		t.Fatal("symlink escaped")
	}
	os.Remove(filepath.Join(root, "safe.mp4"))
	os.Symlink(filepath.Join(outside, "secret.mp4"), filepath.Join(root, "safe.mp4"))
	w := request(s, "GET", "/api/v1/assets/"+id+"/stream", "")
	if w.Code != 404 || strings.Contains(w.Body.String(), root) {
		t.Fatal(w.Code, w.Body)
	}
}
func TestScanOfflineAndRecovery(t *testing.T) {
	s, root := testServer(t)
	id := seed(t, s, root, "old.mp4", 1000)
	offline := root + "-offline"
	if e := os.Rename(root, offline); e != nil {
		t.Fatal(e)
	}
	defer os.Rename(offline, root)
	s.scan(context.Background(), "test")
	a, e := s.asset(context.Background(), id)
	if e != nil || !a.Available {
		t.Fatal("offline scan pruned catalog")
	}
	if request(s, "GET", "/api/v1/feed", "").Body.String() != "{\"items\":[],\"nextCursor\":\"\"}\n" {
		t.Fatal("offline source leaked into feed")
	}
	if e = os.Rename(offline, root); e != nil {
		t.Fatal(e)
	}
	os.Remove(filepath.Join(root, "old.mp4"))
	os.WriteFile(filepath.Join(root, "new.mp4"), []byte("corrupt video"), 0600)
	s.scan(context.Background(), "test")
	a, _ = s.asset(context.Background(), id)
	if a.Available {
		t.Fatal("missing file remained available")
	}
	newID := stableID("asset_", "test\x00new.mp4")
	a, e = s.asset(context.Background(), newID)
	if e != nil || !a.Available || a.DurationMs != 0 {
		t.Fatal("probe fallback failed", a, e)
	}
}
func TestScanCancellationDoesNotPrune(t *testing.T) {
	s, root := testServer(t)
	id := seed(t, s, root, "old.mp4", 1000)
	os.Remove(filepath.Join(root, "old.mp4"))
	ctx, cancel := context.WithCancel(context.Background())
	cancel()
	s.scan(ctx, "test")
	a, _ := s.asset(context.Background(), id)
	if !a.Available {
		t.Fatal("cancelled scan pruned asset")
	}
}
func TestFeedSnapshotAndState(t *testing.T) {
	s, root := testServer(t)
	a := seed(t, s, root, "a.mp4", 600001)
	b := seed(t, s, root, "b.mp4", 300000)
	var first struct {
		Items []FeedItem `json:"items"`
		Next  string     `json:"nextCursor"`
	}
	w := request(s, "GET", "/api/v1/feed?limit=1", "")
	if w.Code != 200 {
		t.Fatal(w.Body)
	}
	json.Unmarshal(w.Body.Bytes(), &first)
	if len(first.Items) != 1 || first.Next == "" {
		t.Fatal(w.Body)
	}
	secondURL := "/api/v1/feed?limit=2&cursor=" + first.Next
	before := request(s, "GET", secondURL, "").Body.String()
	seed(t, s, root, "c.mp4", 300000)
	if after := request(s, "GET", secondURL, "").Body.String(); after != before {
		t.Fatal("cursor changed after import")
	}
	seen := map[string]bool{}
	cursor := ""
	count := 0
	for {
		path := "/api/v1/feed?limit=2"
		if cursor != "" {
			path += "&cursor=" + cursor
		}
		var p struct {
			Items []FeedItem `json:"items"`
			Next  string     `json:"nextCursor"`
		}
		w := request(s, "GET", path, "")
		if w.Code != 200 {
			t.Fatal(w.Body)
		}
		json.Unmarshal(w.Body.Bytes(), &p)
		for _, i := range p.Items {
			if i.EndMs <= i.StartMs || i.EndMs-i.StartMs > 300000 || seen[i.SegmentID] {
				t.Fatal(i)
			}
			seen[i.SegmentID] = true
			count++
		}
		cursor = p.Next
		if cursor == "" {
			break
		}
	}
	if count != 5 {
		t.Fatal("segment count", count)
	}
	for _, field := range []string{"like", "favorite", "hidden"} {
		for i := 0; i < 2; i++ {
			if w := request(s, "PUT", "/api/v1/assets/"+a+"/"+field, `{"value":true}`); w.Code != 200 {
				t.Fatal(w.Body)
			}
		}
	}
	for i := 0; i < 2; i++ {
		if request(s, "PUT", "/api/v1/assets/"+b+"/progress", `{"positionMs":123}`).Code != 200 {
			t.Fatal("progress")
		}
	}
	state, _ := s.asset(context.Background(), a)
	if !state.Liked || !state.Favorite || !state.Hidden {
		t.Fatal(state)
	}
	if strings.Contains(request(s, "GET", "/api/v1/feed", "").Body.String(), a) {
		t.Fatal("hidden asset returned")
	}
	if !strings.Contains(request(s, "GET", "/api/v1/favorites", "").Body.String(), a) || !strings.Contains(request(s, "GET", "/api/v1/history", "").Body.String(), b) {
		t.Fatal("collections")
	}
	if request(s, "PUT", "/api/v1/assets/"+b+"/progress", `{"positionMs":-1}`).Code != 400 || request(s, "PUT", "/api/v1/assets/"+b+"/like", `{}`).Code != 400 {
		t.Fatal("invalid state accepted")
	}
}
func TestSecurityAndConcurrentWrites(t *testing.T) {
	s, root := testServer(t)
	id := seed(t, s, root, "a.mp4", 1000)
	hash := sha256.Sum256([]byte("test-token"))
	s.cfg.TokenHash = hex.EncodeToString(hash[:])
	if request(s, "GET", "/api/v1/health", "").Code != 401 {
		t.Fatal("auth bypass")
	}
	for _, basic := range []bool{false, true} {
		r := httptest.NewRequest("GET", "/api/v1/health", nil)
		if basic {
			r.SetBasicAuth("lvf", "test-token")
		} else {
			r.Header.Set("Authorization", "Bearer test-token")
		}
		w := httptest.NewRecorder()
		s.Handler().ServeHTTP(w, r)
		if w.Code != 200 {
			t.Fatal("valid token rejected")
		}
	}
	r := httptest.NewRequest("PUT", "/api/v1/assets/"+id+"/like", strings.NewReader(`{"value":true}`))
	r.Header.Set("Authorization", "Bearer test-token")
	r.Header.Set("Origin", "http://evil.invalid")
	w := httptest.NewRecorder()
	s.Handler().ServeHTTP(w, r)
	if w.Code != 403 {
		t.Fatal("origin accepted")
	}
	s.cfg.TokenHash = ""
	var wg sync.WaitGroup
	for i := 0; i < 20; i++ {
		wg.Add(1)
		go func() {
			defer wg.Done()
			if request(s, "PUT", "/api/v1/assets/"+id+"/like", `{"value":true}`).Code != 200 {
				t.Error("concurrent write failed")
			}
		}()
	}
	wg.Wait()
	body := request(s, "GET", "/api/v1/assets/"+id, "").Body.String()
	if strings.Contains(body, root) || strings.Contains(body, "relativePath") {
		t.Fatal("private path leaked")
	}
}
func TestBackupAndMigration(t *testing.T) {
	s, root := testServer(t)
	id := seed(t, s, root, "a.mp4", 1000)
	request(s, "PUT", "/api/v1/assets/"+id+"/favorite", `{"value":true}`)
	path := filepath.Join(t.TempDir(), "backup.db")
	if _, e := s.db.Exec("VACUUM INTO ?", path); e != nil {
		t.Fatal(e)
	}
	db, e := OpenStore(path)
	if e != nil {
		t.Fatal(e)
	}
	defer db.Close()
	var version, favorite int
	if e = db.QueryRow("PRAGMA user_version").Scan(&version); e != nil || version != 1 {
		t.Fatal(version, e)
	}
	if e = db.QueryRow("SELECT favorite FROM state WHERE asset_id=?", id).Scan(&favorite); e != nil || favorite != 1 {
		t.Fatal(favorite, e)
	}
}
func TestHTTPDisconnect(t *testing.T) {
	s, root := testServer(t)
	id := seed(t, s, root, "a.mp4", 1000)
	f, _ := os.OpenFile(filepath.Join(root, "a.mp4"), os.O_RDWR, 0600)
	f.Truncate(64 << 20)
	f.Close()
	ts := httptest.NewServer(s.Handler())
	defer ts.Close()
	res, e := http.Get(ts.URL + "/api/v1/assets/" + id + "/stream")
	if e != nil {
		t.Fatal(e)
	}
	io.CopyN(io.Discard, res.Body, 1024)
	res.Body.Close()
	deadline := time.Now().Add(2 * time.Second)
	for s.active.Load() != 0 && time.Now().Before(deadline) {
		time.Sleep(10 * time.Millisecond)
	}
	if s.active.Load() != 0 {
		t.Fatal("disconnected stream still active")
	}
}
func TestConfig(t *testing.T) {
	for _, listen := range []string{"0.0.0.0:8090", ":8090", "localhost:8090", "192.168.1.1:8090"} {
		c := Config{Listen: listen, SegmentDurationMs: 300000, MaxStreams: 2}
		if c.Validate() == nil {
			t.Fatal("invalid config", listen)
		}
	}
}
func TestExposureFiltersNewSessions(t *testing.T) {
	s, root := testServer(t)
	seed(t, s, root, "a.mp4", 1000)
	var p struct {
		Items []FeedItem `json:"items"`
	}
	json.Unmarshal(request(s, "GET", "/api/v1/feed", "").Body.Bytes(), &p)
	if len(p.Items) != 1 {
		t.Fatal(p)
	}
	if request(s, "PUT", "/api/v1/segments/"+p.Items[0].SegmentID+"/exposure", `{"completed":true}`).Code != 200 {
		t.Fatal("exposure not saved")
	}
	if bytes.Contains(request(s, "GET", "/api/v1/feed", "").Body.Bytes(), []byte(p.Items[0].SegmentID)) {
		t.Fatal("completed segment returned")
	}
}

func TestFileChangedDuringProbeIsDeferred(t *testing.T) {
	s, root := testServer(t)
	id := seed(t, s, root, "changing.mp4", 1000)
	path := filepath.Join(root, "changing.mp4")
	os.WriteFile(path, []byte("changed before scan"), 0600)
	script := filepath.Join(t.TempDir(), "probe")
	os.WriteFile(script, []byte("#!/bin/sh\nprintf '{\"format\":{\"duration\":\"9\"},\"streams\":[]}'\nprintf x >> \"$LVF_MUTATE_FILE\"\n"), 0700)
	t.Setenv("LVF_MUTATE_FILE", path)
	s.cfg.FFprobe = script
	s.scan(context.Background(), "test")
	a, e := s.asset(context.Background(), id)
	if e != nil || a.Available || a.DurationMs != 1000 {
		t.Fatal("changed scan result was committed", a, e)
	}
}
func TestRangeRateAndStreamLimits(t *testing.T) {
	s, root := testServer(t)
	id := seed(t, s, root, "a.mp4", 1000)
	path := "/api/v1/assets/" + id + "/stream"
	s.rangeAt = time.Now()
	s.rangeTokens = 0
	r := httptest.NewRequest("GET", path, nil)
	r.Header.Set("Range", "bytes=0-1")
	w := httptest.NewRecorder()
	s.Handler().ServeHTTP(w, r)
	if w.Code != 429 || w.Header().Get("Retry-After") != "1" {
		t.Fatal(w.Code, w.Header())
	}
	s.streams <- struct{}{}
	s.streams <- struct{}{}
	if w = request(s, "GET", path, ""); w.Code != 503 {
		t.Fatal(w.Code)
	}
	<-s.streams
	<-s.streams
}
