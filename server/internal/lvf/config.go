package lvf

import (
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"errors"
	"io"
	"net"
	"os"
	"path/filepath"
	"regexp"
	"time"
)

type SourceConfig struct {
	ID   string `json:"id"`
	Name string `json:"name"`
	Root string `json:"rootPath"`
}
type Config struct {
	Listen              string         `json:"listen"`
	Database            string         `json:"database"`
	TokenHash           string         `json:"tokenHash"`
	SegmentDurationMs   int64          `json:"segmentDurationMs"`
	ScanIntervalSeconds int            `json:"scanIntervalSeconds"`
	FFprobe             string         `json:"ffprobe"`
	MaxStreams          int            `json:"maxStreams"`
	Sources             []SourceConfig `json:"sources"`
}

func LoadConfig(path string) (Config, error) {
	c := Config{Listen: "127.0.0.1:8090", Database: "state/catalog.db", SegmentDurationMs: 300000, ScanIntervalSeconds: 900, FFprobe: "ffprobe", MaxStreams: 4}
	f, err := os.Open(path)
	if err != nil {
		return c, err
	}
	defer f.Close()
	d := json.NewDecoder(f)
	d.DisallowUnknownFields()
	if err = d.Decode(&c); err != nil {
		return c, err
	}
	if d.Decode(new(any)) != io.EOF {
		return c, errors.New("configuration must contain one JSON object")
	}
	return c, c.Validate()
}
func (c *Config) Validate() error {
	host, _, err := net.SplitHostPort(c.Listen)
	if err != nil || net.ParseIP(host) == nil || net.ParseIP(host).IsUnspecified() {
		return errors.New("listen must use an explicit IP address, not a wildcard")
	}
	if c.SegmentDurationMs < 1000 || c.MaxStreams < 1 || c.MaxStreams > 64 || c.ScanIntervalSeconds < 0 {
		return errors.New("invalid resource limits")
	}
	if c.TokenHash != "" {
		b, e := hex.DecodeString(c.TokenHash)
		if e != nil || len(b) != sha256.Size {
			return errors.New("tokenHash must be SHA-256 hex")
		}
	}
	if !net.ParseIP(host).IsLoopback() && c.TokenHash == "" {
		return errors.New("LAN listeners require tokenHash")
	}
	seen := map[string]bool{}
	for i := range c.Sources {
		s := &c.Sources[i]
		if !regexp.MustCompile(`^[A-Za-z0-9_-]{1,64}$`).MatchString(s.ID) || seen[s.ID] {
			return errors.New("source ids must be nonempty and unique")
		}
		seen[s.ID] = true
		if s.Root == "" {
			return errors.New("source rootPath must be nonempty")
		}
		s.Root, err = filepath.Abs(s.Root)
		if err != nil {
			return err
		}
		s.Root = filepath.Clean(s.Root)
		dbPath, e := filepath.Abs(c.Database)
		if e != nil {
			return e
		}
		relative, e := filepath.Rel(s.Root, dbPath)
		if e == nil && filepath.IsLocal(relative) {
			return errors.New("database must be outside media roots")
		}
	}
	return nil
}
func stableID(prefix, value string) string {
	sum := sha256.Sum256([]byte(value))
	return prefix + hex.EncodeToString(sum[:16])
}
func now() string { return time.Now().UTC().Format(time.RFC3339Nano) }
