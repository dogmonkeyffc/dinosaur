package server

import (
	"dinosaur/internal/deviceauth"
	"testing"
	"time"
)

func TestNativeLifetimeAndAdminRevocation(t *testing.T) {
	s, db := fixture(t)
	setupAdmin(t, s)
	admin := loginAs(t, s, "admin", testPassword)
	status(t, request(t, s, "POST", "/api/admin/users", credentials{"viewer", testPassword}, &admin, nil), 201)
	viewer := loginAs(t, s, "viewer", testPassword)
	phone := exchangeMobile(t, s, mobileTicket(t, s, viewer))
	minimum := time.Now().Add(90*24*time.Hour - time.Minute).Unix()
	if phone.ExpiresAt < minimum {
		t.Fatal("short device lifetime")
	}
	setExpiry := func(at int64) {
		if _, err := db.DB.Exec("UPDATE sessions SET expires_at=? WHERE kind='device'", at); err != nil {
			t.Fatal(err)
		}
	}
	setExpiry(time.Now().Add(time.Hour).Unix())
	me := func(code int) { status(t, request(t, s, "GET", "/api/auth/me", nil, nil, bearer(phone.Token)), code) }
	me(200)
	devices, err := db.Devices(t.Context(), phone.User.ID, "")
	if err != nil || len(devices) != 1 || devices[0].ExpiresAt < minimum {
		t.Fatal(devices, err)
	}
	terminals, err := db.Terminals(t.Context(), true)
	if err != nil || len(terminals) != 1 || terminals[0].Online {
		t.Fatal(terminals, err)
	}
	path := "/api/admin/terminals/" + devices[0].ID + "/revoke"
	payload := map[string]int64{"current_user_id": phone.User.ID}
	status(t, request(t, s, "POST", path, payload, &viewer, nil), 403)
	status(t, request(t, s, "POST", path, payload, &admin, nil), 200)
	me(401)
	phone = exchangeMobile(t, s, mobileTicket(t, s, viewer))
	setExpiry(time.Now().Unix() - 1)
	me(401)
	if s.config.SessionTTL == deviceauth.SessionLifetime {
		t.Fatal("browser lifetime changed")
	}
}
