package streaming

import (
	"context"
	"fmt"
	"io"
	"os"

	"dinosaur/internal/media"
)

// ReadExternal converts styled text to WebVTT without transcoding the video.
// Full files are cached because clients treat external tracks as a single document.
func (e *SubtitleExtractor) ReadExternal(ctx context.Context, root, relative string) ([]byte, error) {
	path, err := media.ResolveFile(root, relative)
	if err != nil {
		return nil, ErrSubtitle
	}
	info, err := os.Stat(path)
	if err != nil || info.Size() > 16*1024*1024 {
		return nil, ErrSubtitle
	}
	key := fmt.Sprintf("external:%s:%d:%d", path, info.Size(), info.ModTime().UnixNano())
	e.mu.Lock()
	cached := e.cache[key]
	e.mu.Unlock()
	if cached != nil {
		return cached, nil
	}
	select {
	case e.slots <- struct{}{}:
		defer func() { <-e.slots }()
	case <-ctx.Done():
		return nil, ctx.Err()
	default:
		return nil, ErrBusy
	}
	file, err := os.Open(path)
	if err != nil {
		return nil, err
	}
	defer file.Close()
	raw, err := io.ReadAll(io.LimitReader(file, 16*1024*1024+1))
	if err != nil {
		return nil, err
	}
	data, err := assWebVTT(raw)
	if err != nil {
		return nil, err
	}
	if ctx.Err() != nil {
		return nil, ctx.Err()
	}
	e.mu.Lock()
	defer e.mu.Unlock()
	if _, exists := e.cache[key]; !exists {
		if len(e.order) >= 24 {
			delete(e.cache, e.order[0])
			e.order = e.order[1:]
		}
		e.order = append(e.order, key)
		e.cache[key] = data
	}
	return data, nil
}
