package store

import (
	"context"
	"dinosaur/internal/media"
	"dinosaur/internal/television"
)

type Followed struct {
	SavedItem
	Count  int         `json:"episode_count"`
	Unseen int         `json:"unseen"`
	Fresh  int         `json:"fresh"`
	Resume *media.Item `json:"resume,omitempty"`
}

func (s *Store) Following(ctx context.Context, user int64) ([]Followed, error) {
	rows, err := s.DB.QueryContext(ctx, `SELECT s.id,`+seriesTitle+`,s.poster_key,f.baseline,
 m.id,e.season_number,e.episode_number,m.title,coalesce(p.position,0),coalesce(p.watched,0),coalesce(p.updated_at,0),m.poster_key
 FROM following f JOIN tv_series s ON s.id=f.series_id JOIN tv_episodes e ON e.series_id=s.id
 JOIN media_items m ON m.id=e.media_id LEFT JOIN visible_playback_progress p ON p.media_id=m.id AND p.user_id=f.user_id
 WHERE f.user_id=? AND m.missing=0 AND `+libraryVisible("s.library_id")+`
 ORDER BY f.id DESC,e.season_number,e.episode_number,m.id`, user, libraryViewer(ctx))
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	out := []Followed{}
	var episodes []media.Item
	finish := func() {
		if len(out) > 0 && out[len(out)-1].Unseen > 0 {
			out[len(out)-1].Resume = television.ResumeEpisode(episodes)
		}
		episodes = nil
	}
	for rows.Next() {
		var v Followed
		var item media.Item
		var baseline int64
		if err = rows.Scan(&v.ID, &v.Title, &v.PosterKey, &baseline, &item.ID, &item.SeasonNumber, &item.EpisodeNumber, &item.Title, &item.Position, &item.Watched, &item.LastPlayedAt, &item.PosterKey); err != nil {
			return nil, err
		}
		if len(out) == 0 || out[len(out)-1].ID != v.ID {
			finish()
			v.Type = "tv"
			out = append(out, v)
		}
		entry := &out[len(out)-1]
		if entry.PosterKey == "" {
			entry.PosterKey = item.PosterKey
		}
		entry.Count++
		if !item.Watched {
			entry.Unseen++
			if item.ID > baseline && item.Position == 0 {
				entry.Fresh++
			}
		}
		episodes = append(episodes, item)
	}
	finish()
	return out, rows.Err()
}
