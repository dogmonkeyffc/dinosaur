package server

import (
	"net/http"
	"strconv"

	"dinosaur/internal/auth"
	"dinosaur/internal/diagnostics"
)

func (s *Server) mountClientErrors(mux *http.ServeMux) {
	mux.Handle("POST /api/client-errors", s.require(false, http.HandlerFunc(s.saveClientError)))
	mux.Handle("GET /api/admin/client-errors", s.require(true, http.HandlerFunc(s.listClientErrors)))
}
func (s *Server) saveClientError(w http.ResponseWriter, r *http.Request) {
	who := current(r)
	if !who.device {
		fail(w, 403, "device_required", "device session required")
		return
	}
	if !s.rate(w, auth.Limit{Key: "reports:" + strconv.FormatInt(who.user.ID, 10), Max: 60}) {
		return
	}
	var event diagnostics.Report
	r.Body = http.MaxBytesReader(w, r.Body, 4096)
	if !decodeJSON(w, r, &event) {
		return
	}
	if !event.Valid() {
		fail(w, 400, "invalid_report", "invalid client report")
		return
	}
	if err := s.store.SaveClientError(r.Context(), who.user.ID, event); err != nil {
		s.internal(w, r, err)
		return
	}
	w.WriteHeader(204)
}
func (s *Server) listClientErrors(w http.ResponseWriter, r *http.Request) {
	items, err := s.store.ClientErrors(r.Context())
	if err != nil {
		s.internal(w, r, err)
		return
	}
	writeJSON(w, 200, map[string]any{"items": items})
}
