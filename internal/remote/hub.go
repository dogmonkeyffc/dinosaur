package remote

import (
	"crypto/rand"
	"sync"
	"time"
)

type State struct {
	Volume      *int    `json:"volume,omitempty"`
	Muted       bool    `json:"muted"`
	FixedVolume bool    `json:"fixed_volume"`
	Burn        bool    `json:"burn"`
	Name        string  `json:"name"`
	Media       int64   `json:"media"`
	Title       string  `json:"title"`
	Position    int64   `json:"position"`
	Duration    int64   `json:"duration"`
	Playing     bool    `json:"playing"`
	Series      int64   `json:"series"`
	Next        int64   `json:"next"`
	Ack         string  `json:"ack"`
	Speed       float64 `json:"speed"`
	Subtitle    *int    `json:"subtitle"`
	Audio       *int    `json:"audio"`
	Quality     string  `json:"quality"`
}
type Target struct {
	State
	ID    string `json:"id"`
	Owner int64  `json:"owner"`
}
type Command struct {
	Burn     bool    `json:"burn"`
	Explicit bool    `json:"explicit"`
	ID       string  `json:"id"`
	Kind     string  `json:"kind"`
	Media    int64   `json:"media"`
	Position int64   `json:"position"`
	Speed    float64 `json:"speed"`
	Subtitle *int    `json:"subtitle"`
	Audio    *int    `json:"audio"`
	Quality  string  `json:"quality"`
}

func (c Command) Valid() bool {
	if c.Position < 0 || c.Position > 86400000 || c.Media < 0 || len(c.ID) > 64 {
		return false
	}
	if c.Speed != 0 && (c.Speed < 0.5 || c.Speed > 2) {
		return false
	}
	if c.Audio != nil && (*c.Audio < 0 || *c.Audio > 4096) {
		return false
	}
	if c.Subtitle != nil && (*c.Subtitle < -4096 || *c.Subtitle > 4096) {
		return false
	}
	switch c.Quality {
	case "", "auto", "original", "1080", "720", "480":
	default:
		return false
	}
	switch c.Kind {
	case "open":
		return c.Media > 0
	case "pause", "play", "seek", "speed", "quality", "audio", "subtitle", "next":
		return c.Media > 0
	case "up", "down", "left", "right", "ok", "back", "home", "volume_up", "volume_down", "mute", "unmute":
		return true
	}
	return false
}

type queued struct {
	command  Command
	deadline time.Time
}
type screen struct {
	Target
	seen  time.Time
	queue []queued
}
type Hub struct {
	mu      sync.Mutex
	devices map[string]*screen
}

func (h *Hub) prune(now time.Time) {
	for key, t := range h.devices {
		if now.Sub(t.seen) > 8*time.Second {
			delete(h.devices, key)
			continue
		}
		for len(t.queue) > 0 && !now.Before(t.queue[0].deadline) {
			t.queue = t.queue[1:]
		}
	}
}
func (h *Hub) Poll(now time.Time, key string, owner int64, state State) *Command {
	h.mu.Lock()
	defer h.mu.Unlock()
	h.prune(now)
	if h.devices == nil {
		h.devices = make(map[string]*screen)
	}
	t := h.devices[key]
	if t == nil {
		t = &screen{Target: Target{ID: rand.Text(), Owner: owner}}
		h.devices[key] = t
	}
	t.State = state
	t.seen = now
	if len(t.queue) == 0 {
		return nil
	}
	cmd := t.queue[0].command
	t.queue = t.queue[1:]
	return &cmd
}
func (h *Hub) List(now time.Time, user int64, admin bool) []Target {
	h.mu.Lock()
	defer h.mu.Unlock()
	h.prune(now)
	out := []Target{}
	for _, t := range h.devices {
		if t.Owner == user || admin {
			out = append(out, t.Target)
		}
	}
	return out
}
func (h *Hub) Send(now time.Time, user int64, admin bool, id string, c Command) bool {
	h.mu.Lock()
	defer h.mu.Unlock()
	h.prune(now)
	for _, t := range h.devices {
		if t.ID != id || (!admin && user != t.Owner) {
			continue
		}
		if len(t.queue) >= 8 || (c.Kind != "open" && c.Media != 0 && c.Media != t.Media) {
			return false
		}
		t.queue = append(t.queue, queued{c, now.Add(6 * time.Second)})
		return true
	}
	return false
}
