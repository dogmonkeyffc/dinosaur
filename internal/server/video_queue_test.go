package server

import (
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"testing"

	"dinosaur/internal/media"
	"dinosaur/internal/store"
)

func TestWebVideoQueue(t *testing.T) {
	s, db := fixture(t)
	setupAdmin(t, s)
	admin := loginAs(t, s, "admin", testPassword)
	for _, name := range []string{"Cats", "Other"} {
		root := t.TempDir()
		lib, err := db.SaveLibrary(t.Context(), store.Library{Name: name, Type: "video", RootPath: root})
		if err != nil {
			t.Fatal(err)
		}
		for i := 1; i <= 26; i++ {
			title := fmt.Sprintf("cat%02d", i)
			if i == 26 {
				title = "dog"
			}
			file := title + ".mp4"
			if err := os.WriteFile(filepath.Join(root, file), []byte("0123456789"), 0600); err != nil {
				t.Fatal(err)
			}
			item := media.Item{LibraryID: lib.ID, RelativePath: file, Title: title, Duration: 10, VideoCodec: "h264", Size: 10}
			if err := db.SaveMedia(t.Context(), item, 1); err != nil {
				t.Fatal(err)
			}
		}
	}
	for url, want := range map[string]string{
		"24?queue=1":       "[24 25 26]",
		"24?queue=1&q=cat": "[24 25]",
		"26?queue=1":       "[26]",
		"24":               "[]",
	} {
		w := request(t, s, "GET", "/api/playback/"+url, nil, &admin, nil)
		status(t, w, 200)
		var result struct {
			Queue []int64 `json:"video_queue"`
		}
		if err := json.Unmarshal(w.Body.Bytes(), &result); err != nil {
			t.Fatal(err)
		}
		if fmt.Sprint(result.Queue) != want {
			t.Fatalf("%s: %v", url, result.Queue)
		}
	}
}
