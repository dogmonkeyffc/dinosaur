package server

import (
	"dinosaur/internal/auth"
	"encoding/json"
	"testing"
)

func TestExternalPlayer(t *testing.T) {
	s, db, user, _ := playbackFixture(t)
	path := "/api/playback/1/external"
	status(t, request(t, s, "POST", path, nil, nil, nil), 401)
	w := request(t, s, "POST", path, nil, &user, nil)
	status(t, w, 200)
	var link struct{ Ticket string }
	if err := json.Unmarshal(w.Body.Bytes(), &link); err != nil {
		t.Fatal(err)
	}
	query := "?ticket=" + link.Ticket
	status(t, request(t, s, "GET", "/api/playback/2/external"+query, nil, nil, nil), 401)
	if head := request(t, s, "HEAD", path+query, nil, nil, nil); head.Code != 200 || head.Body.Len() != 0 {
		t.Fatal(head.Code)
	}
	w = request(t, s, "GET", path+query+"&mode=compatible", nil, nil, map[string]string{"Range": "bytes=2-5"})
	if w.Code != 206 {
		t.Fatal(w.Code)
	}
	if w.Body.String() != "2345" {
		t.Fatal(w.Body.String())
	}
	if err := db.DeleteSession(t.Context(), auth.TokenHash(user.cookie.Value)); err != nil {
		t.Fatal(err)
	}
	status(t, request(t, s, "GET", path+query, nil, nil, nil), 401)
}
