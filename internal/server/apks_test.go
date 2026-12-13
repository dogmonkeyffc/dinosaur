package server

import (
	"context"
	"crypto/sha256"
	"dinosaur/internal/apk"
	"encoding/json"
	"fmt"
	"net/http/httptest"
	"os"
	"testing"
)

func TestAPKToken(t *testing.T) {
	s, db := fixture(t)
	setupAdmin(t, s)
	admin := loginAs(t, s, "admin", testPassword)
	const path = "/api/admin/apks"
	hash, err := s.hasher.Hash(context.Background(), testPassword)
	if err != nil {
		t.Fatal(err)
	}
	if _, err := db.CreateUser(context.Background(), "viewer", hash, "user", false); err != nil {
		t.Fatal(err)
	}
	viewer := loginAs(t, s, "viewer", testPassword)
	status(t, request(t, s, "POST", path, nil, &viewer, nil), 403)
	status(t, request(t, s, "POST", path+"/token", nil, &viewer, nil), 403)
	post := func(token string, want int) {
		t.Helper()
		status(t, request(t, s, "POST", path, nil, nil, map[string]string{"Authorization": "Bearer " + token}), want)
	}
	issue := func() string {
		w := request(t, s, "POST", path+"/token", nil, &admin, nil)
		status(t, w, 201)
		var body struct{ Token string }
		if json.Unmarshal(w.Body.Bytes(), &body) != nil || body.Token == "" {
			t.Fatal("missing PAT")
		}
		return body.Token
	}
	status(t, request(t, s, "POST", path, nil, &admin, map[string]string{"X-CSRF-Token": ""}), 403)
	status(t, request(t, s, "GET", "/api/apks/tv", nil, nil, nil), 401)
	first := issue()
	post(first, 400)
	status(t, request(t, s, "GET", "/api/apks/tv", nil, nil, map[string]string{"Authorization": "Bearer " + first}), 401)
	second := issue()
	post(first, 401)
	post(second, 400)
	status(t, request(t, s, "DELETE", path+"/token", nil, &admin, nil), 204)
	post(second, 401)
	expired := issue()
	if _, err := db.DB.Exec("UPDATE apk_tokens SET expires_at=0"); err != nil {
		t.Fatal(err)
	}
	post(expired, 401)
}

func TestAPKRelease(t *testing.T) {
	path := os.Getenv("TEST_APK")
	if path == "" {
		t.Skip("set TEST_APK to a signed preview APK")
	}
	s, _ := fixture(t)
	setupAdmin(t, s)
	admin := loginAs(t, s, "admin", testPassword)
	token := request(t, s, "POST", "/api/admin/apks/token", nil, &admin, nil)
	var pat struct{ Token string }
	json.Unmarshal(token.Body.Bytes(), &pat)
	upload := func(path string, want int) apk.Release {
		t.Helper()
		f, err := os.Open(path)
		if err != nil {
			t.Fatal(err)
		}
		defer f.Close()
		r := httptest.NewRequest("POST", "/api/admin/apks", f)
		r.Header.Set("Authorization", "Bearer "+pat.Token)
		w := httptest.NewRecorder()
		s.Handler().ServeHTTP(w, r)
		status(t, w, want)
		var release apk.Release
		json.Unmarshal(w.Body.Bytes(), &release)
		return release
	}
	release := upload(path, 201)
	data, err := os.ReadFile(path)
	if err != nil {
		t.Fatal(err)
	}
	data[len(data)/2] ^= 1
	invalid := t.TempDir() + "/broken.apk"
	if err := os.WriteFile(invalid, data, 0600); err != nil {
		t.Fatal(err)
	}
	upload(invalid, 400)
	upload(path, 201)
	if old := os.Getenv("TEST_APK_OLD"); old != "" {
		upload(old, 409)
	}
	w := request(t, s, "GET", "/api/apks/"+release.Client+"/download", nil, &admin, nil)
	if w.Code != 200 {
		t.Fatal(w.Code)
	}
	if fmt.Sprintf("%x", sha256.Sum256(w.Body.Bytes())) != release.SHA {
		t.Fatal("download mismatch")
	}
}
