package server

import "net/http"

func (s *Server) mountSaved(mux *http.ServeMux) {
	mux.Handle("GET /api/me/recommendations", s.require(false, http.HandlerFunc(s.recommendations)))
	mux.Handle("GET /api/me/viewing-stats", s.require(false, http.HandlerFunc(s.viewingStats)))
	mux.Handle("GET /api/me/favorites", s.require(false, http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		items, err := s.store.Saved(r.Context(), current(r).user.ID)
		if err != nil {
			s.internal(w, r, err)
			return
		}
		for i, v := range items {
			if v.Type == "tv" {
				items[i].PosterURL = seriesPosterURL(v.ID, v.PosterKey)
			} else {
				items[i].PosterURL = mediaPosterURL(v.ID, v.PosterKey)
			}
		}
		writeJSON(w, 200, map[string]any{"items": items})
	})))
	mux.Handle("GET /api/me/following", s.require(false, http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		items, err := s.store.Following(r.Context(), current(r).user.ID)
		if err != nil {
			s.internal(w, r, err)
			return
		}
		for i, v := range items {
			items[i].PosterURL = seriesPosterURL(v.ID, v.PosterKey)
		}
		writeJSON(w, 200, map[string]any{"items": items})
	})))
	for _, method := range []string{"GET", "PUT"} {
		mux.Handle(method+" /api/me/following/tv/{id}", s.require(false, http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			r.SetPathValue("kind", "tv")
			r.SetPathValue("follow", "yes")
			s.favorite(w, r)
		})))
		mux.Handle(method+" /api/me/favorites/{kind}/{id}", s.require(false, http.HandlerFunc(s.favorite)))
	}
}
func (s *Server) favorite(w http.ResponseWriter, r *http.Request) {
	id, ok := libraryID(w, r)
	if !ok {
		return
	}
	var body struct {
		Enabled *bool `json:"enabled"`
	}
	if r.Method == "PUT" {
		if !decodeJSON(w, r, &body) {
			return
		}
		if body.Enabled == nil {
			fail(w, 400, "invalid", "missing enabled")
			return
		}
	}
	enabled, err := s.store.Favorite(r.Context(), current(r).user.ID, r.PathValue("kind"), id, r.PathValue("follow") == "yes", body.Enabled)
	if err != nil {
		s.playbackError(w, err)
		return
	}
	writeJSON(w, 200, map[string]bool{"enabled": enabled})
}

func (s *Server) recommendations(w http.ResponseWriter, r *http.Request) {
	items, err := s.store.Recommendations(r.Context(), current(r).user.ID)
	if err != nil {
		s.internal(w, r, err)
		return
	}
	for i, v := range items {
		if v.Type == "tv" {
			items[i].PosterURL = seriesPosterURL(v.ID, v.PosterKey)
		} else {
			items[i].PosterURL = mediaPosterURL(v.ID, v.PosterKey)
		}
	}
	writeJSON(w, 200, map[string]any{"items": items})
}
