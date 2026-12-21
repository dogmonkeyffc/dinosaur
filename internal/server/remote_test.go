package server

import (
	"encoding/json"
	"testing"
	"time"

	"dinosaur/internal/remote"
)

func TestRemotePlayback(t *testing.T) {
	s, _ := fixture(t)
	setupAdmin(t, s)
	admin := loginAs(t, s, "admin", testPassword)
	status(t, request(t, s, "GET", "/api/remote", nil, &admin, nil), 403)
	tv := exchangeMobile(t, s, mobileTicket(t, s, admin))
	phone := exchangeMobile(t, s, mobileTicket(t, s, admin))
	volume := 42
	poll := func() *remote.Command {
		w := request(t, s, "POST", "/api/remote/poll", remote.State{Name: "TV", Volume: &volume, Muted: true}, nil, bearer(tv.Token))
		status(t, w, 200)
		var result struct{ Command *remote.Command }
		if err := json.Unmarshal(w.Body.Bytes(), &result); err != nil {
			t.Fatal(err)
		}
		return result.Command
	}
	if poll() != nil {
		t.Fatal("unexpected command")
	}
	w := request(t, s, "GET", "/api/remote", nil, nil, bearer(phone.Token))
	status(t, w, 200)
	var list struct{ Items []remote.Target }
	if err := json.Unmarshal(w.Body.Bytes(), &list); err != nil || len(list.Items) != 1 {
		t.Fatal(w.Body.String())
	}
	path := "/api/remote/" + list.Items[0].ID
	if list.Items[0].Volume == nil || *list.Items[0].Volume != 42 || !list.Items[0].Muted {
		t.Fatal("missing volume state")
	}
	for _, kind := range []string{"volume_up", "volume_down", "mute", "unmute"} {
		status(t, request(t, s, "POST", path, remote.Command{Kind: kind}, nil, bearer(phone.Token)), 202)
		if got := poll(); got == nil || got.Kind != kind {
			t.Fatal("volume command failed", kind)
		}
	}
	cmd := remote.Command{Kind: "open", Media: 42, Position: 35791, Explicit: true, Burn: true, Speed: 1.25}
	w = request(t, s, "POST", path, cmd, nil, bearer(phone.Token))
	status(t, w, 202)
	var receipt struct{ ID string }
	if err := json.Unmarshal(w.Body.Bytes(), &receipt); err != nil || receipt.ID == "" {
		t.Fatal(w.Body.String())
	}
	cmd.ID = receipt.ID
	if got := poll(); got == nil || *got != cmd || poll() != nil {
		t.Fatal("handoff failed", got)
	}
	cmd.Kind = "pause"
	status(t, request(t, s, "POST", path, cmd, nil, bearer(phone.Token)), 409)
	cmd.Kind = "invalid"
	status(t, request(t, s, "POST", path, cmd, nil, bearer(phone.Token)), 400)
}

func TestRemoteIsolationAndExpiry(t *testing.T) {
	var h remote.Hub
	now := time.Now()
	state := remote.State{Name: "TV"}
	h.Poll(now, "tv", 1, state)
	id := h.List(now, 1, false)[0].ID
	c := remote.Command{Kind: "home"}
	if len(h.List(now, 2, false)) != 0 || h.Send(now, 2, false, id, c) {
		t.Fatal("other account accessed TV")
	}
	if !h.Send(now, 2, true, id, c) || !h.Send(now, 1, false, id, c) {
		t.Fatal("authorized command rejected")
	}
	if h.Poll(now.Add(7*time.Second), "tv", 1, state) != nil {
		t.Fatal("expired command delivered")
	}
	if len(h.List(now.Add(16*time.Second), 1, false)) != 0 {
		t.Fatal("offline device visible")
	}
}
