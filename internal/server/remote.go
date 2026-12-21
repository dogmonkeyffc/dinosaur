package server

import (
	"crypto/rand"
	"net/http"
	"time"

	"dinosaur/internal/auth"
	"dinosaur/internal/remote"
)

func (s *Server) mountRemote(mux *http.ServeMux) {
	hub := new(remote.Hub)
	handle := func(path string, fn http.HandlerFunc) {
		mux.Handle(path, s.require(false, http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			if !current(r).device {
				fail(w, 403, "device_required", "device session required")
				return
			}
			w.Header().Set("Cache-Control", "no-store")
			fn(w, r)
		})))
	}
	handle("POST /api/remote/poll", func(w http.ResponseWriter, r *http.Request) {
		var state remote.State
		if !decodeJSON(w, r, &state) {
			return
		}
		if state.Volume != nil && (*state.Volume < 0 || *state.Volume > 100) || len(state.Name) > 256 || len(state.Title) > 2048 || len(state.Ack) > 64 || len(state.Quality) > 16 || state.Position < 0 || state.Duration < 0 {
			fail(w, 400, "invalid_state", "invalid playback state")
			return
		}
		who := current(r)
		cmd := hub.Poll(time.Now(), auth.TokenHash(who.token), who.user.ID, state)
		writeJSON(w, 200, map[string]any{"command": cmd})
	})
	handle("GET /api/remote", func(w http.ResponseWriter, r *http.Request) {
		u := current(r).user
		writeJSON(w, 200, map[string]any{"items": hub.List(time.Now(), u.ID, u.Role == "admin")})
	})
	handle("POST /api/remote/{id}", func(w http.ResponseWriter, r *http.Request) {
		var cmd remote.Command
		if !decodeJSON(w, r, &cmd) {
			return
		}
		if !cmd.Valid() {
			fail(w, 400, "invalid_command", "invalid remote command")
			return
		}
		u := current(r).user
		cmd.ID = rand.Text()
		if !hub.Send(time.Now(), u.ID, u.Role == "admin", r.PathValue("id"), cmd) {
			fail(w, 409, "remote_unavailable", "电视已离线或播放内容已改变")
			return
		}
		writeJSON(w, 202, map[string]string{"id": cmd.ID})
	})
}
