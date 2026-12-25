package server

import (
	"errors"
	"net/http"
	"time"

	"dinosaur/internal/disk"
	"dinosaur/internal/disk/local"
)

func (s *Server) mountSystem(mux *http.ServeMux) {
	mux.Handle("GET /api/admin/library-health", s.require(true, http.HandlerFunc(s.libraryHealth)))
	mux.Handle("GET /api/playback/tv-subtitles", s.require(false, http.HandlerFunc(s.tvSubtitles)))
	mux.Handle("PUT /api/admin/system/tv-subtitles", s.require(true, http.HandlerFunc(s.setTVSubtitles)))
	mux.Handle("GET /api/admin/system/disks", s.require(true, http.HandlerFunc(s.diskUsage)))
	mux.Handle("GET /api/admin/system/disk-health", s.require(true, http.HandlerFunc(s.diskHealth)))
}

func (s *Server) diskHealth(w http.ResponseWriter, r *http.Request) {
	w.Header().Set("Cache-Control", "no-store")
	report, err := local.DiskHealth(s.config.DataDir, time.Now())
	if err != nil {
		s.internal(w, r, err)
		return
	}
	writeJSON(w, http.StatusOK, report)
}

func (s *Server) diskUsage(w http.ResponseWriter, r *http.Request) {
	w.Header().Set("Cache-Control", "no-store")
	report, err := s.disks.Read(r.Context())
	if errors.Is(err, disk.ErrUnsupported) {
		fail(w, 501, "disk_usage_unsupported", "disk usage is not supported on this platform")
		return
	}
	if err != nil {
		s.internal(w, r, err)
		return
	}
	writeJSON(w, 200, report)
}

func (s *Server) libraryHealth(w http.ResponseWriter, r *http.Request) {
	items, err := s.store.LibraryHealth(r.Context())
	if err != nil {
		s.internal(w, r, err)
		return
	}
	writeJSON(w, 200, items)
}
