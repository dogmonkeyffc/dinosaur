package server

import (
	"dinosaur/internal/media"
	"dinosaur/internal/store"
	"dinosaur/internal/television"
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

func TestFollowing(t *testing.T) {
	s, db := fixture(t)
	setupAdmin(t, s)
	admin := loginAs(t, s, "admin", testPassword)
	ctx := t.Context()
	lib, err := db.SaveLibrary(ctx, store.Library{Name: "Series", Type: "tv", RootPath: t.TempDir()})
	if err != nil {
		t.Fatal(err)
	}
	path := "/api/me/following"
	for i, name := range []string{"Example.S01E01.mp4", "Example.S02E01.mp4"} {
		ep, _ := television.ParseEpisode(name)
		if err := db.SaveEpisode(ctx, media.Item{LibraryID: lib.ID, RelativePath: name, Title: ep.Title}, ep, 1); err != nil {
			t.Fatal(err)
		}
		if i == 0 {
			status(t, request(t, s, "PUT", path+"/tv/1", map[string]bool{"enabled": true}, &admin, nil), 200)
		}
	}
	w := request(t, s, "GET", path, nil, &admin, nil)
	status(t, w, 200)
	for _, key := range []string{`"unseen":2`, `"fresh":1`, `"resume":{`} {
		if !strings.Contains(w.Body.String(), key) {
			t.Fatal(w.Body.String())
		}
	}
}
