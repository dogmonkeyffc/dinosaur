package server

import (
	"encoding/json"
	"testing"

	"dinosaur/internal/playback"
)

func TestTVSubtitleScale(t *testing.T) {
	s, _ := fixture(t)
	setupAdmin(t, s)
	admin := loginAs(t, s, "admin", testPassword)
	status(t, request(t, s, "POST", "/api/admin/users", credentials{"viewer", testPassword}, &admin, nil), 201)
	viewer := loginAs(t, s, "viewer", testPassword)
	tv := exchangeMobile(t, s, mobileTicket(t, s, viewer))
	const read = "/api/playback/tv-subtitles"
	const write = "/api/admin/system/tv-subtitles"
	verify := func(want int) {
		t.Helper()
		response := request(t, s, "GET", read, nil, nil, bearer(tv.Token))
		status(t, response, 200)
		var result playback.TVSubtitles
		if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil || result.ScalePercent != want {
			t.Fatalf("expected %d, got %s", want, response.Body.String())
		}
	}
	status(t, request(t, s, "GET", read, nil, nil, nil), 401)
	verify(200)
	input := playback.TVSubtitles{ScalePercent: 150}
	status(t, request(t, s, "PUT", write, input, &viewer, nil), 403)
	status(t, request(t, s, "PUT", write, input, nil, bearer(tv.Token)), 403)
	status(t, request(t, s, "PUT", write, input, &admin, map[string]string{"X-CSRF-Token": ""}), 403)
	for _, value := range []int{0, 74, 251} {
		status(t, request(t, s, "PUT", write, playback.TVSubtitles{ScalePercent: value}, &admin, nil), 400)
	}
	verify(200)
	for _, value := range []int{75, 250, 150} {
		status(t, request(t, s, "PUT", write, playback.TVSubtitles{ScalePercent: value}, &admin, nil), 200)
		verify(value)
	}
}
