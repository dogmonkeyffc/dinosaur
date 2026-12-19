package streaming

import (
	"bytes"
	"html"
	"regexp"
	"strconv"
	"strings"
	"unicode/utf8"
)

var assBlocks = regexp.MustCompile(`\{[^}]*\}|[^{}]+`)
var assDrawing = regexp.MustCompile(`\\p([0-9]+)\b`)

// assWebVTT retains dialogue timing while omitting drawing commands and styles.
func assWebVTT(raw []byte) ([]byte, error) {
	if len(raw) > 16*1024*1024 || !utf8.Valid(raw) {
		return nil, ErrSubtitle
	}
	output := &subtitleBuffer{}
	output.WriteString("WEBVTT\n\n")
	events := false
	fields := []string{"layer", "start", "end", "style", "name", "marginl", "marginr", "marginv", "effect", "text"}
	for _, line := range strings.Split(strings.TrimPrefix(string(raw), "\ufeff"), "\n") {
		line = strings.TrimSpace(line)
		if strings.HasPrefix(line, "[") {
			events = strings.EqualFold(line, "[Events]")
			continue
		}
		if !events {
			continue
		}
		key, value, ok := strings.Cut(line, ":")
		if !ok {
			continue
		}
		if strings.EqualFold(key, "Format") {
			fields = strings.Split(strings.ToLower(strings.TrimSpace(value)), ",")
			for i := range fields {
				fields[i] = strings.TrimSpace(fields[i])
			}
			continue
		}
		if !strings.EqualFold(key, "Dialogue") {
			continue
		}
		if len(fields) == 0 || fields[len(fields)-1] != "text" {
			return nil, ErrSubtitle
		}
		values := strings.SplitN(strings.TrimSpace(value), ",", len(fields))
		if len(values) != len(fields) {
			return nil, ErrSubtitle
		}
		attrs := map[string]string{}
		for i, name := range fields {
			attrs[name] = values[i]
		}
		start, a := subtitleSeconds(strings.TrimSpace(attrs["start"]))
		end, b := subtitleSeconds(strings.TrimSpace(attrs["end"]))
		if !a || !b || start < 0 || end <= start {
			continue
		}
		var text strings.Builder
		drawing := false
		for _, part := range assBlocks.FindAllString(attrs["text"], -1) {
			if strings.HasPrefix(part, "{") {
				for _, mode := range assDrawing.FindAllStringSubmatch(part, -1) {
					n, _ := strconv.Atoi(mode[1])
					drawing = n != 0
				}
			} else if !drawing {
				text.WriteString(part)
			}
		}
		content := strings.NewReplacer(`\N`, "\n", `\n`, "\n", `\h`, " ").Replace(text.String())
		content = strings.TrimSpace(content)
		if content == "" {
			continue
		}
		if _, err := output.Write([]byte(subtitleClock(start) + " --> " + subtitleClock(end) + "\n" + html.EscapeString(content) + "\n\n")); err != nil {
			return nil, err
		}
	}
	if bytes.Equal(output.Bytes(), []byte("WEBVTT\n\n")) {
		return nil, ErrSubtitle
	}
	return output.Bytes(), nil
}
