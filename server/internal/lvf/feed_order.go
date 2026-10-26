package lvf

import (
	"encoding/binary"
	"math/rand/v2"
)

type feedCandidate struct {
	segment, asset string
	start, end     int64
}

// Randomly interleave sampled segments without adjacent videos. Near the end,
// reserve enough slots for the most frequent remaining video so a long video's
// extra samples do not clump at the tail. The sampler caps each video at three.
func scatterFeed(candidates []feedCandidate, seed []byte) []feedCandidate {
	rng := rand.New(rand.NewPCG(binary.LittleEndian.Uint64(seed[:8]), binary.LittleEndian.Uint64(seed[8:16])))
	pool := append([]feedCandidate(nil), candidates...)
	counts := map[string]int{}
	maxCount := 0
	for _, c := range candidates {
		counts[c.asset]++
		maxCount = max(maxCount, counts[c.asset])
	}
	ordered := make([]feedCandidate, 0, len(candidates))
	last := ""
	for len(pool) > 0 {
		forced := ""
		if len(pool)%2 == 1 && len(pool) <= 2*maxCount-1 {
			for _, c := range pool {
				if counts[c.asset] == (len(pool)+1)/2 && c.asset != last {
					forced = c.asset
					break
				}
			}
		}
		i := rng.IntN(len(pool))
		for offset := range len(pool) {
			j := (i + offset) % len(pool)
			if (forced != "" && pool[j].asset == forced) || (forced == "" && pool[j].asset != last) {
				i = j
				break
			}
		}
		chosen := pool[i]
		ordered = append(ordered, chosen)
		last = chosen.asset
		counts[last]--
		pool[i] = pool[len(pool)-1]
		pool = pool[:len(pool)-1]
	}
	return ordered
}
