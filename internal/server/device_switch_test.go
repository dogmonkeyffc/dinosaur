package server

import (
	"context"
	"encoding/json"
	"testing"

	"dinosaur/internal/deviceauth"
)

func TestTerminalSwitch(t *testing.T) {
	s, db := fixture(t)
	setupAdmin(t, s)
	admin := loginAs(t, s, "admin", testPassword)
	status(t, request(t, s, "POST", "/api/admin/users", credentials{"viewer", testPassword}, &admin, nil), 201)
	viewer := loginAs(t, s, "viewer", testPassword)
	target, err := db.UserByName(context.Background(), "viewer")
	if err != nil {
		t.Fatal(err)
	}
	tv := exchangeMobile(t, s, mobileTicket(t, s, admin))
	other := exchangeMobile(t, s, mobileTicket(t, s, viewer))
	const list = "/api/admin/terminals"
	const poll = "/api/devices/switch"
	status(t, request(t, s, "GET", list, nil, &viewer, nil), 403)
	status(t, request(t, s, "GET", list, nil, nil, bearer(tv.Token)), 403)
	status(t, request(t, s, "POST", poll, nil, &admin, nil), 403)
	status(t, request(t, s, "POST", poll, nil, nil, bearer(tv.Token)), 200)
	w := request(t, s, "GET", list, nil, &admin, nil)
	status(t, w, 200)
	var result struct{ Devices []deviceauth.Terminal }
	if err := json.Unmarshal(w.Body.Bytes(), &result); err != nil || len(result.Devices) != 1 {
		t.Fatal(w.Body.String())
	}
	path := list + "/" + result.Devices[0].ID + "/switch"
	input := map[string]int64{"user_id": target.ID, "current_user_id": tv.User.ID}
	status(t, request(t, s, "POST", path, input, &viewer, nil), 403)
	status(t, request(t, s, "POST", path, input, &admin, map[string]string{"X-CSRF-Token": ""}), 403)
	status(t, request(t, s, "POST", path, input, &admin, nil), 202)
	status(t, request(t, s, "POST", path, input, &admin, nil), 409)
	untouched := request(t, s, "POST", poll, nil, nil, bearer(other.Token))
	status(t, untouched, 200)
	var reply deviceauth.Session
	if json.Unmarshal(untouched.Body.Bytes(), &reply) != nil || reply.Token != "" {
		t.Fatal("wrong device switched")
	}
	changed := request(t, s, "POST", poll, nil, nil, bearer(tv.Token))
	status(t, changed, 200)
	if json.Unmarshal(changed.Body.Bytes(), &reply) != nil || reply.User.ID != target.ID || reply.Token == tv.Token || reply.ExpiresAt != tv.ExpiresAt {
		t.Fatal("incorrect session")
	}
	status(t, request(t, s, "GET", "/api/auth/me", nil, nil, bearer(tv.Token)), 401)
	status(t, request(t, s, "GET", "/api/auth/me", nil, nil, bearer(reply.Token)), 200)
	status(t, request(t, s, "GET", "/api/admin/users", nil, nil, bearer(reply.Token)), 403)
	input["user_id"], input["current_user_id"] = tv.User.ID, target.ID
	status(t, request(t, s, "POST", path, input, &admin, nil), 409)
}

func TestTerminalSwitchCancellation(t *testing.T) {
	s, db := fixture(t)
	setupAdmin(t, s)
	admin := loginAs(t, s, "admin", testPassword)
	status(t, request(t, s, "POST", "/api/admin/users", credentials{"viewer", testPassword}, &admin, nil), 201)
	target, err := db.UserByName(context.Background(), "viewer")
	if err != nil {
		t.Fatal(err)
	}
	device := exchangeMobile(t, s, mobileTicket(t, s, admin))
	poll := func() {
		w := request(t, s, "POST", "/api/devices/switch", nil, nil, bearer(device.Token))
		status(t, w, 200)
		var got deviceauth.Session
		if json.Unmarshal(w.Body.Bytes(), &got) != nil || got.Token != "" {
			t.Fatal("cancelled switch issued a session")
		}
	}
	poll()
	devices, err := db.OnlineTerminals(context.Background())
	if err != nil || len(devices) != 1 {
		t.Fatal("terminal missing")
	}
	path := "/api/admin/terminals/" + devices[0].ID + "/switch"
	input := map[string]int64{"current_user_id": device.User.ID, "user_id": target.ID}
	queue := func(code int) { status(t, request(t, s, "POST", path, input, &admin, nil), code) }
	queue(202)
	if err := db.SetDisabled(context.Background(), target.ID, true); err != nil {
		t.Fatal(err)
	}
	queue(409)
	if err := db.SetDisabled(context.Background(), target.ID, false); err != nil {
		t.Fatal(err)
	}
	poll()
	queue(202)
	if _, err := db.DB.Exec("UPDATE device_switches SET deadline=0"); err != nil {
		t.Fatal(err)
	}
	poll()
	queue(202)
	request(t, s, "POST", "/api/auth/logout", nil, &admin, nil)
	poll()
}
