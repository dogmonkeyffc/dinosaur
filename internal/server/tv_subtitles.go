package server

import (
	"net/http"

	"dinosaur/internal/playback"
)

func (s *Server) tvSubtitles(w http.ResponseWriter, r *http.Request) {
	settings, err := s.store.TVSubtitles(r.Context())
	if err != nil {
		s.internal(w, r, err)
		return
	}
	writeJSON(w, 200, settings)
}

func (s *Server) setTVSubtitles(w http.ResponseWriter, r *http.Request) {
	var settings playback.TVSubtitles
	if !decodeJSON(w, r, &settings) {
		return
	}
	if !settings.Valid() {
		fail(w, 400, "invalid_tv_subtitle_scale", "TV subtitle scale must be 75–250 percent")
		return
	}
	if err := s.store.SetTVSubtitles(r.Context(), settings); err != nil {
		s.internal(w, r, err)
		return
	}
	writeJSON(w, 200, settings)
}
