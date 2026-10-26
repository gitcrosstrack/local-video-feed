package lvf

import (
	"encoding/json"
	"fmt"
	"strings"
	"testing"
)

func TestScatteredFeedAvoidsRepeatsAndRetainsCandidates(t *testing.T) {
	for seed := 0; seed < 100; seed++ {
		input := []feedCandidate{}
		for _, asset := range []string{"a", "b", "c", "d"} {
			for i := range 3 {
				input = append(input, feedCandidate{segment: fmt.Sprintf("%s%d", asset, i), asset: asset})
			}
		}
		entropy := make([]byte, 16)
		entropy[0] = byte(seed)
		got := scatterFeed(input, entropy)
		seen := map[string]bool{}
		for i, item := range got {
			if seen[item.segment] || (i > 0 && got[i-1].asset == item.asset) {
				t.Fatalf("seed %d: duplicate or adjacent repeat: %+v", seed, got)
			}
			seen[item.segment] = true
		}
		if len(seen) != len(input) {
			t.Fatal("lost candidates")
		}
	}
	if got := scatterFeed([]feedCandidate{{segment: "a1", asset: "a"}, {segment: "a2", asset: "a"}}, make([]byte, 16)); len(got) != 2 {
		t.Fatal("single-video library must still work")
	}
}

func TestFeedSamplingAndHiddenRecovery(t *testing.T) {
	s, root := testServer(t)
	ids := []string{}
	for i := range 8 {
		ids = append(ids, seed(t, s, root, fmt.Sprintf("long-%d.mp4", i), 300000*20))
	}
	type page struct {
		Items []FeedItem `json:"items"`
		Next  string     `json:"nextCursor"`
	}
	first := request(s, "GET", "/api/v1/feed?limit=5", "")
	var p page
	if first.Code != 200 || json.Unmarshal(first.Body.Bytes(), &p) != nil {
		t.Fatal(first.Body)
	}
	all := append([]FeedItem{}, p.Items...)
	for p.Next != "" {
		path := "/api/v1/feed?limit=5&cursor=" + p.Next
		before := request(s, "GET", path, "")
		if before.Code != 200 || before.Body.String() != request(s, "GET", path, "").Body.String() {
			t.Fatal("unstable pagination")
		}
		if err := json.Unmarshal(before.Body.Bytes(), &p); err != nil {
			t.Fatal(err)
		}
		all = append(all, p.Items...)
	}
	counts, seen := map[string]int{}, map[string]bool{}
	for i, item := range all {
		counts[item.AssetID]++
		if seen[item.SegmentID] || (i > 0 && all[i-1].AssetID == item.AssetID) {
			t.Fatal("repeat", all)
		}
		seen[item.SegmentID] = true
	}
	if len(all) != 24 || len(counts) != 8 {
		t.Fatal("unbalanced sample", counts)
	}
	for _, count := range counts {
		if count != 3 {
			t.Fatal("per-video quota", counts)
		}
	}
	// Preserve an existing cursor, then hide a video which occurs later in it.
	json.Unmarshal(first.Body.Bytes(), &p)
	id := all[8].AssetID
	if request(s, "PUT", "/api/v1/assets/"+id+"/hidden", `{"value":true}`).Code != 200 {
		t.Fatal("hide")
	}
	if strings.Contains(request(s, "GET", "/api/v1/feed?limit=100&cursor="+p.Next, "").Body.String(), id) {
		t.Fatal("hidden video leaked from old cursor")
	}
	if !strings.Contains(request(s, "GET", "/api/v1/hidden?limit=1", "").Body.String(), id) {
		t.Fatal("hidden list missing video")
	}
	if request(s, "PUT", "/api/v1/assets/"+id+"/hidden", `{"value":false}`).Code != 200 {
		t.Fatal("restore")
	}
	if strings.Contains(request(s, "GET", "/api/v1/hidden", "").Body.String(), id) {
		t.Fatal("restored video remains hidden")
	}
	if !strings.Contains(request(s, "GET", "/api/v1/feed?limit=100", "").Body.String(), id) {
		t.Fatal("restored video not eligible")
	}
}

func TestOneLongVideoDoesNotClumpAtTail(t *testing.T) {
	input := []feedCandidate{}
	for i := range 3 {
		input = append(input, feedCandidate{segment: fmt.Sprintf("long-%d", i), asset: "long"})
	}
	for i := range 26 {
		input = append(input, feedCandidate{segment: fmt.Sprintf("short-%d", i), asset: fmt.Sprintf("short-%d", i)})
	}
	orders := map[string]bool{}
	for seed := range 100 {
		entropy := make([]byte, 16)
		entropy[0] = byte(seed)
		out := scatterFeed(input, entropy)
		order := ""
		for i, c := range out {
			if i > 0 && c.asset == out[i-1].asset {
				t.Fatalf("avoidable repeat with seed %d: %+v", seed, out)
			}
			order += c.segment + ","
		}
		orders[order] = true
	}
	if len(orders) < 90 {
		t.Fatal("shuffle lacks variety", len(orders))
	}
}
