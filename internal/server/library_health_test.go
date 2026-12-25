package server

import (
	"strings"
	"testing"
)

func TestLibraryHealth(t *testing.T) {
	s, _, admin, _ := playbackFixture(t)
	path := "/api/admin/library-health"
	status(t, request(t, s, "GET", path, nil, nil, nil), 401)
	w := request(t, s, "GET", path, nil, &admin, nil)
	status(t, w, 200)
	if !strings.Contains(w.Body.String(), "Movie.mp4") || !strings.Contains(w.Body.String(), "元数据未匹配") {
		t.Fatal(w.Body.String())
	}
}
