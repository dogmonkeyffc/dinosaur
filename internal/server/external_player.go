package server

import (
	"crypto/rand"
	"net/http"
	"sync"
	"time"

	"dinosaur/internal/auth"
	"dinosaur/internal/store"
)

type playerGrant struct {
	media, session string
	expires        time.Time
}

func (s *Server) mountExternalPlayer(mux, routes *http.ServeMux) {
	var mu sync.Mutex
	grants := make(map[string]playerGrant)
	mux.Handle("POST /api/playback/{id}/external", s.require(false, http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		who := current(r)
		if who.device {
			fail(w, 403, "browser_required", "browser session required")
			return
		}
		if _, ok := s.playbackSource(w, r); !ok {
			return
		}
		now := time.Now()
		ticket := rand.Text()
		mu.Lock()
		for key, g := range grants {
			if !now.Before(g.expires) {
				delete(grants, key)
			}
		}
		if len(grants) >= 4096 {
			mu.Unlock()
			fail(w, 429, "busy", "too many links")
			return
		}
		grants[ticket] = playerGrant{r.PathValue("id"), auth.TokenHash(who.token), now.Add(4 * time.Hour)}
		mu.Unlock()
		writeJSON(w, 200, map[string]string{"ticket": ticket})
	})))
	routes.HandleFunc("GET /api/playback/{id}/external", func(w http.ResponseWriter, r *http.Request) {
		mu.Lock()
		g, ok := grants[r.URL.Query().Get("ticket")]
		mu.Unlock()
		if !ok || g.media != r.PathValue("id") || !time.Now().Before(g.expires) {
			fail(w, 401, "invalid_ticket", "invalid or expired playback link")
			return
		}
		ctx := r.Context()
		user, err := s.store.SessionUserKind(ctx, g.session, "browser")
		if err != nil {
			fail(w, 401, "invalid_ticket", "session unavailable")
			return
		}
		if user.Role != "admin" {
			ctx = store.WithLibraryViewer(ctx, user.ID)
		}
		r = r.Clone(ctx)
		r.URL.RawQuery = "mode=original"
		s.servePlaybackStream(w, r)
	})
}
