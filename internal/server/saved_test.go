package server

import (
	"strings"
	"testing"
)

func TestFavorites(t *testing.T) {
	s, _, admin, _ := playbackFixture(t)
	path := "/api/me/favorites"
	status(t, request(t, s, "POST", "/api/admin/users", credentials{"viewer", testPassword}, &admin, nil), 201)
	viewer := loginAs(t, s, "viewer", testPassword)
	status(t, request(t, s, "GET", path, nil, nil, nil), 401)
	for _, on := range []bool{true, true, false} {
		w := request(t, s, "PUT", path+"/movie/1", map[string]bool{"enabled": on}, &admin, nil)
		status(t, w, 200)
		other := request(t, s, "GET", path, nil, &viewer, nil)
		status(t, other, 200)
		if strings.Contains(other.Body.String(), "Movie") {
			t.Fatal("favorite leaked")
		}
		w = request(t, s, "GET", path, nil, &admin, nil)
		status(t, w, 200)
		if strings.Contains(w.Body.String(), "Movie") != on {
			t.Fatal(w.Body.String())
		}
	}
}
