package server

import (
	"errors"
	"net/http"

	"dinosaur/internal/auth"
	"dinosaur/internal/deviceauth"
)

func (s *Server) terminals(w http.ResponseWriter, r *http.Request) {
	items, err := s.store.OnlineTerminals(r.Context())
	if err != nil {
		s.internal(w, r, err)
		return
	}
	writeJSON(w, 200, map[string]any{"devices": items})
}

func (s *Server) switchAccount(w http.ResponseWriter, r *http.Request) {
	var body struct {
		Owner  int64 `json:"current_user_id"`
		Target int64 `json:"user_id"`
	}
	if !decodeJSON(w, r, &body) {
		return
	}
	err := s.store.QueueSwitch(r.Context(), auth.TokenHash(current(r).token), r.PathValue("id"), body.Owner, body.Target)
	if errors.Is(err, deviceauth.ErrConflict) {
		fail(w, 409, "switch_conflict", "device or account unavailable")
		return
	}
	if err != nil {
		s.internal(w, r, err)
		return
	}
	writeJSON(w, 202, map[string]bool{"pending": true})
}

func (s *Server) pollSwitch(w http.ResponseWriter, r *http.Request) {
	who := current(r)
	if !who.device {
		fail(w, 403, "device_required", "device session required")
		return
	}
	session, err := deviceauth.ReceiveSwitch(r.Context(), s.store, who.token)
	if errors.Is(err, deviceauth.ErrPending) {
		writeJSON(w, 200, map[string]bool{"pending": false})
		return
	}
	if err != nil {
		s.internal(w, r, err)
		return
	}
	writeJSON(w, 200, session)
}
