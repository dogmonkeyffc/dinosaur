package server

import (
	"strings"
	"testing"
)

func TestClientErrorAccessAndReplay(t *testing.T) {
	s, db := fixture(t)
	setupAdmin(t, s)
	admin := loginAs(t, s, "admin", testPassword)
	status(t, request(t, s, "POST", "/api/admin/users", credentials{"viewer", testPassword}, &admin, nil), 201)
	viewer := loginAs(t, s, "viewer", testPassword)
	device := exchangeMobile(t, s, mobileTicket(t, s, viewer))
	const path = "/api/client-errors"
	const list = "/api/admin/client-errors"
	body := map[string]any{"id": "abcdefab-0123-4abc-babc-0123456789ab", "client": "tv", "sdk": 33, "version": "1.0.11",
		"kind": "playback", "media": 1071, "position": 37000, "occurred": 1797000000, "code": 2000, "mode": "direct", "reason": "READ", "action": "RETRY", "cause": "PlaybackException>EOFException"}
	status(t, request(t, s, "POST", path, body, &viewer, nil), 403)
	status(t, request(t, s, "GET", list, nil, &viewer, nil), 403)
	for range 2 {
		status(t, request(t, s, "POST", path, body, nil, bearer(device.Token)), 204)
	}
	body["cause"] = "https://local/path?secret"
	status(t, request(t, s, "POST", path, body, nil, bearer(device.Token)), 400)
	w := request(t, s, "GET", list, nil, &admin, nil)
	status(t, w, 200)
	if strings.Count(w.Body.String(), "EOFException") != 1 {
		t.Fatal(w.Body.String())
	}
	items, err := db.ClientErrors(t.Context())
	if err != nil || len(items) != 1 || items[0].Code != 2000 {
		t.Fatal(err, items)
	}
}
