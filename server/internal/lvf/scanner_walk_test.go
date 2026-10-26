package lvf

import (
	"context"
	"io/fs"
	"os"
	"path/filepath"
	"reflect"
	"sort"
	"testing"
)

func TestMediaWalkSkipsNASAuxiliaryContent(t *testing.T) {
	root := t.TempDir()
	for _, path := range []string{"movie.mp4", "Films/episode.mkv", ".hidden.mp4", "._movie.mp4", ".thumbnails/cached.mp4", ".backup/old.mp4", "$RECYCLE.BIN/deleted.mp4", "RECYCLER/deleted.mp4", "Recycled/deleted.mp4", "System Volume Information/cache.mp4", "lost+found/recovered.mp4"} {
		full := filepath.Join(root, path)
		if err := os.MkdirAll(filepath.Dir(full), 0700); err != nil {
			t.Fatal(err)
		}
		if err := os.WriteFile(full, []byte("test"), 0600); err != nil {
			t.Fatal(err)
		}
	}
	outside := t.TempDir()
	if err := os.WriteFile(filepath.Join(outside, "outside.mp4"), []byte("test"), 0600); err != nil {
		t.Fatal(err)
	}
	if err := os.Symlink(outside, filepath.Join(root, "linked")); err != nil {
		t.Fatal(err)
	}
	r, err := os.OpenRoot(root)
	if err != nil {
		t.Fatal(err)
	}
	defer r.Close()
	var got []string
	err = walkBatched(context.Background(), r, ".", func(path string, d fs.DirEntry, err error) error {
		if err != nil {
			return err
		}
		if !d.IsDir() {
			got = append(got, path)
		}
		return nil
	})
	if err != nil {
		t.Fatal(err)
	}
	sort.Strings(got)
	want := []string{filepath.Join("Films", "episode.mkv"), "movie.mp4"}
	if !reflect.DeepEqual(got, want) {
		t.Fatalf("indexed auxiliary/deleted content: got %q, want %q", got, want)
	}
}
