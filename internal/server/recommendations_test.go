package server

import (
	"dinosaur/internal/media"
	"dinosaur/internal/store"
	"strings"
	"testing"
)

func TestRecommendations(t *testing.T) {
	s, db, admin, _ := playbackFixture(t)
	ctx := t.Context()
	lib, err := db.SaveLibrary(ctx, store.Library{Name: "Second", Type: "movie", RootPath: t.TempDir()})
	if err != nil {
		t.Fatal(err)
	}
	for _, item := range []media.Item{{LibraryID: 1, Title: "Related", RelativePath: "related.mp4"}, {LibraryID: lib.ID, Title: "Other", RelativePath: "other.mp4"}} {
		if err := db.SaveMedia(ctx, item, 1); err != nil {
			t.Fatal(err)
		}
	}
	status(t, request(t, s, "PUT", "/api/me/favorites/movie/1", map[string]bool{"enabled": true}, &admin, nil), 200)
	path := "/api/me/recommendations"
	status(t, request(t, s, "GET", path, nil, nil, nil), 401)
	w := request(t, s, "GET", path, nil, &admin, nil)
	status(t, w, 200)
	body := w.Body.String()
	if strings.Contains(body, "Movie") || !strings.Contains(body, "Related") || strings.Index(body, "Related") >= strings.Index(body, "Other") {
		t.Fatal(body)
	}
}
