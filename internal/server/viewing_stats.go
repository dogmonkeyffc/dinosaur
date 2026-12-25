package server

import "net/http"

func (s *Server) viewingStats(w http.ResponseWriter, r *http.Request) {
	items, err := s.store.ViewingStats(r.Context(), current(r).user.ID)
	if err != nil {
		s.internal(w, r, err)
		return
	}
	writeJSON(w, 200, map[string]any{"items": items})
}
