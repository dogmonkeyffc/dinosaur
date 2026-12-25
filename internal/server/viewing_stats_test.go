package server

import (
	"strings"
	"testing"
)

func TestViewingStats(t *testing.T) {
	s, _, admin, _ := playbackFixture(t)
	path := "/api/me/viewing-stats"
	status(t, request(t, s, "GET", path, nil, nil, nil), 401)
	for _, position := range []int{100, 125} {
		status(t, request(t, s, "PUT", "/api/playback/1/progress", map[string]int{"position": position}, &admin, nil), 200)
	}
	w := request(t, s, "GET", path, nil, &admin, nil)
	status(t, w, 200)
	if strings.Count(w.Body.String(), `"seconds":125`) != 2 {
		t.Fatal(w.Body.String())
	}
}
