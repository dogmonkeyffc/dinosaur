package server

import (
	"errors"
	"net/http"
	"path/filepath"
	"strings"
	"time"

	"dinosaur/internal/apk"
	"dinosaur/internal/auth"
)

const apkPrefix = "dino_apk_"
const previewCertificate = "fac61745dc0903786fb9ede62a962b399f7348f0bb6f899b8332667591033b9c"

func (s *Server) mountAPKs(m *http.ServeMux) {
	s.apks.Dir = filepath.Join(s.config.DataDir, "apks")
	s.apks.Certificate = previewCertificate
	m.Handle("GET /api/apks/{client}", s.require(false, http.HandlerFunc(s.readAPK)))
	m.Handle("GET /api/apks/{client}/download", s.require(false, http.HandlerFunc(s.readAPK)))
	m.Handle("POST /api/admin/apks/token", s.require(true, http.HandlerFunc(s.apkToken)))
	m.Handle("DELETE /api/admin/apks/token", s.require(true, http.HandlerFunc(s.apkToken)))
	m.HandleFunc("POST /api/admin/apks", s.authorizeAPK)
}

func (s *Server) apkToken(w http.ResponseWriter, r *http.Request) {
	var token, hash string
	expiry := time.Now().Add(90 * 24 * time.Hour)
	if r.Method == "POST" {
		value, err := auth.NewToken()
		if err != nil {
			s.internal(w, r, err)
			return
		}
		token = apkPrefix + value
		hash = auth.TokenHash(token)
	}
	if err := s.store.SetAPKToken(r.Context(), current(r).user.ID, hash, expiry); err != nil {
		s.internal(w, r, err)
		return
	}
	w.Header().Set("Cache-Control", "no-store")
	if token == "" {
		w.WriteHeader(204)
		return
	}
	writeJSON(w, 201, map[string]any{"token": token, "expires_at": expiry})
}

func (s *Server) authorizeAPK(w http.ResponseWriter, r *http.Request) {
	header := r.Header.Get("Authorization")
	if !strings.HasPrefix(header, "Bearer "+apkPrefix) {
		s.require(true, http.HandlerFunc(s.uploadAPK)).ServeHTTP(w, r)
		return
	}
	_, cookieErr := r.Cookie(cookieName)
	if cookieErr == nil || len(r.Header.Values("Authorization")) != 1 {
		fail(w, 401, "invalid_token", "ambiguous credentials")
		return
	}
	ok, err := s.store.ValidAPKToken(r.Context(), auth.TokenHash(strings.TrimPrefix(header, "Bearer ")))
	if err != nil {
		s.internal(w, r, err)
		return
	}
	if !ok {
		fail(w, 401, "invalid_token", "invalid upload token")
		return
	}
	s.uploadAPK(w, r)
}

func (s *Server) uploadAPK(w http.ResponseWriter, r *http.Request) {
	if r.ContentLength > apk.Limit {
		fail(w, 413, "apk_too_big", "APK exceeds 128 MiB")
		return
	}
	controller := http.NewResponseController(w)
	deadline := time.Now().Add(5 * time.Minute)
	controller.SetReadDeadline(deadline)
	controller.SetWriteDeadline(deadline)
	release, err := s.apks.Publish(r.Body)
	switch {
	case errors.Is(err, apk.TooBig):
		fail(w, 413, "apk_too_big", "APK exceeds 128 MiB")
	case errors.Is(err, apk.Invalid):
		fail(w, 400, "invalid_apk", "invalid APK or signer")
	case errors.Is(err, apk.Older):
		fail(w, 409, "old_apk", "version conflict")
	case err != nil:
		s.internal(w, r, err)
	default:
		writeJSON(w, 201, release)
	}
}

func (s *Server) readAPK(w http.ResponseWriter, r *http.Request) {
	download := strings.HasSuffix(r.URL.Path, "/download")
	release, file, err := s.apks.Get(r.PathValue("client"), download)
	if errors.Is(err, apk.Invalid) || (download && release.Code == 0) {
		fail(w, 404, "not_found", "no APK")
		return
	}
	if err != nil {
		s.internal(w, r, err)
		return
	}
	w.Header().Set("Cache-Control", "private, no-store")
	if !download {
		writeJSON(w, 200, release)
		return
	}
	defer file.Close()
	w.Header().Set("Content-Type", "application/vnd.android.package-archive")
	w.Header().Set("Content-Disposition", "attachment; filename=dinosaur-"+release.Client+"-"+release.Version+".apk")
	http.NewResponseController(w).SetWriteDeadline(time.Now().Add(5 * time.Minute))
	http.ServeContent(w, r, "update.apk", time.Time{}, file)
}
