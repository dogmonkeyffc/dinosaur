package store

import (
	"context"

	"dinosaur/internal/playback"
)

func (s *Store) TVSubtitles(ctx context.Context) (playback.TVSubtitles, error) {
	var settings playback.TVSubtitles
	err := s.DB.QueryRowContext(ctx, "SELECT scale_percent FROM tv_subtitles WHERE id=1").Scan(&settings.ScalePercent)
	return settings, err
}

func (s *Store) SetTVSubtitles(ctx context.Context, settings playback.TVSubtitles) error {
	_, err := s.DB.ExecContext(ctx, "UPDATE tv_subtitles SET scale_percent=? WHERE id=1", settings.ScalePercent)
	return err
}
