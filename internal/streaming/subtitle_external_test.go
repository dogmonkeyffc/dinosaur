package streaming

import (
	"context"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"testing"
)

func TestExternalStyledSubtitleConversion(t *testing.T) {
	if _, err := exec.LookPath("ffmpeg"); err != nil {
		t.Skip("FFmpeg required")
	}
	root := t.TempDir()
	video := "episode.mkv"
	os.WriteFile(filepath.Join(root, video), nil, 0600)
	ass := "[Script Info]\nScriptType: v4.00+\n[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\nDialogue: 0,0:00:02.00,0:00:04.00,Default,,0,0,0,,{\\b1}中文\\N第二行\n"
	// Large ASS files contain drawing effects which are stripped during conversion.
	ass += "Dialogue: 0,0:00:02.00,0:00:04.00,Default,,0,0,0,,{\\p1}m 0 0 l 1 1{\\p0}正文\n"
	ass += strings.Repeat("; padding\n", 240000)
	for _, ext := range []string{"ass", "ssa"} {
		name := "episode.chs." + ext
		if err := os.WriteFile(filepath.Join(root, name), []byte(ass), 0600); err != nil {
			t.Fatal(err)
		}
	}
	extractor := NewSubtitleExtractor("ffmpeg")
	tracks := Subtitles(root, video)
	if len(tracks) != 2 {
		t.Fatal(tracks)
	}
	for _, track := range tracks {
		data, err := extractor.ReadExternal(context.Background(), root, track.RelativePath)
		if err != nil || !strings.Contains(string(data), "00:00:02.000 --> 00:00:04.000") ||
			!strings.Contains(string(data), "中文\n第二行") {
			t.Fatalf("%s %v %s", track.Codec, err, data)
		}
		if strings.Contains(string(data), "m 0 0") || !strings.Contains(string(data), "正文") {
			t.Fatal("drawing commands leaked")
		}
		os.WriteFile(filepath.Join(root, track.RelativePath), []byte("invalid"), 0600)
		if _, err := extractor.ReadExternal(context.Background(), root, track.RelativePath); err == nil {
			t.Fatal("stale cache")
		}
	}
	if _, err := extractor.ReadExternal(context.Background(), root, "../secret.ass"); err == nil {
		t.Fatal("path escaped")
	}
}
