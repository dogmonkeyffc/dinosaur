package store

import (
	"context"
	"database/sql"
)

type SavedItem struct {
	ID        int64  `json:"id"`
	Type      string `json:"type"`
	Title     string `json:"title"`
	PosterKey string `json:"-"`
	PosterURL string `json:"poster_url"`
}

func (s *Store) Saved(ctx context.Context, user int64) ([]SavedItem, error) {
	viewer := libraryViewer(ctx)
	rows, err := s.DB.QueryContext(ctx, `
 SELECT m.id,l.type,`+displayTitle+`,COALESCE(NULLIF(md.poster_key,''),m.poster_key),f.id AS ord
 `+mediaFrom+` JOIN favorites f ON f.media_id=m.id
 WHERE f.user_id=? AND m.missing=0 AND `+libraryVisible("m.library_id")+`
 UNION ALL SELECT s.id,'tv',`+seriesTitle+`,COALESCE(NULLIF(s.poster_key,''),(SELECT m.poster_key
 FROM tv_episodes e JOIN media_items m ON m.id=e.media_id WHERE e.series_id=s.id AND m.missing=0 AND m.poster_key<>'' LIMIT 1),''),f.id
 FROM tv_series s JOIN favorites f ON f.series_id=s.id
 WHERE f.user_id=? AND `+seriesVisible+` AND `+libraryVisible("s.library_id")+` ORDER BY ord DESC`, user, viewer, user, viewer)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	items := []SavedItem{}
	for rows.Next() {
		var v SavedItem
		var order int64
		if err = rows.Scan(&v.ID, &v.Type, &v.Title, &v.PosterKey, &order); err != nil {
			return nil, err
		}
		items = append(items, v)
	}
	return items, rows.Err()
}

func (s *Store) Favorite(ctx context.Context, user int64, kind string, id int64, following bool, set *bool) (bool, error) {
	column := "media_id"
	if kind == "tv" {
		if _, err := s.SeriesByID(ctx, id); err != nil {
			return false, err
		}
		column = "series_id"
	} else {
		item, err := s.MediaByID(ctx, id)
		if err != nil {
			return false, err
		}
		if item.Type != kind || kind == "tv" {
			return false, sql.ErrNoRows
		}
	}
	table := "favorites"
	if following {
		if kind != "tv" {
			return false, sql.ErrNoRows
		}
		table = "following"
	}
	where := " WHERE user_id=? AND " + column + "=?"
	if set == nil {
		var exists bool
		err := s.DB.QueryRowContext(ctx, "SELECT EXISTS(SELECT 1 FROM "+table+where+")", user, id).Scan(&exists)
		return exists, err
	}
	q := "DELETE FROM " + table + where
	if *set {
		q = "INSERT INTO favorites(user_id," + column + ") VALUES(?,?) ON CONFLICT DO NOTHING"
	}
	if following && *set {
		q = "INSERT INTO following(user_id,series_id,baseline) VALUES(?,?,(SELECT coalesce(max(id),0) FROM media_items)) ON CONFLICT DO NOTHING"
	}
	_, err := s.DB.ExecContext(ctx, q, user, id)
	return *set, err
}
