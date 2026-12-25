package store

import "context"

type Recommendation struct {
	SavedItem
	LibraryID int64 `json:"library_id"`
}

// Use only visible titles. A series contributes once regardless of its episode count.
func (s *Store) Recommendations(ctx context.Context, user int64) ([]Recommendation, error) {
	viewer := libraryViewer(ctx)
	rows, err := s.DB.QueryContext(ctx, `WITH catalog AS (
 SELECT m.id id,'movie' kind,m.library_id library,`+displayTitle+` title,
 COALESCE(NULLIF(md.poster_key,''),m.poster_key) art,md.original_language lang,
 COALESCE(NULLIF(md.year,0),m.year)/10 decade,
 CASE WHEN f.id IS NOT NULL THEN 5 WHEN p.watched THEN 3 WHEN p.position>0 THEN 1 ELSE 0 END weight
 `+mediaFrom+`
 LEFT JOIN favorites f ON f.media_id=m.id AND f.user_id=?
 LEFT JOIN visible_playback_progress p ON p.media_id=m.id AND p.user_id=?
 WHERE l.type='movie' AND m.missing=0 AND `+libraryVisible("m.library_id")+`
 UNION ALL
 SELECT s.id,'tv',s.library_id,`+seriesTitle+`,coalesce(nullif(s.poster_key,''),max(m.poster_key)),
 json_extract(s.metadata_json,'$.original_language'),s.year/10,
 max(CASE WHEN f.id IS NOT NULL OR t.id IS NOT NULL THEN 5 WHEN p.watched THEN 3 WHEN p.position>0 THEN 1 ELSE 0 END)
 FROM tv_series s JOIN tv_episodes e ON e.series_id=s.id JOIN media_items m ON m.id=e.media_id
 LEFT JOIN favorites f ON f.series_id=s.id AND f.user_id=?
 LEFT JOIN following t ON t.series_id=s.id AND t.user_id=?
 LEFT JOIN visible_playback_progress p ON p.media_id=m.id AND p.user_id=?
 WHERE m.missing=0 AND `+libraryVisible("s.library_id")+` GROUP BY s.id
 ), scored AS (
 SELECT *, 4*sum(weight) OVER(PARTITION BY library)
 + CASE WHEN lang<>'' THEN 2*sum(weight) OVER(PARTITION BY lang) ELSE 0 END
 + CASE WHEN decade>0 THEN sum(weight) OVER(PARTITION BY decade) ELSE 0 END score
 FROM catalog
 ), ranked AS (
 SELECT *,row_number() OVER(PARTITION BY library ORDER BY score DESC, id DESC) rank
 FROM scored WHERE weight=0
 )
 SELECT id,kind,library,title,art FROM ranked ORDER BY score/(1.0+0.15*(rank-1)) DESC,rank,id DESC LIMIT 12`,
		user, user, viewer, user, user, user, viewer)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	items := []Recommendation{}
	for rows.Next() {
		var v Recommendation
		if err := rows.Scan(&v.ID, &v.Type, &v.LibraryID, &v.Title, &v.PosterKey); err != nil {
			return nil, err
		}
		items = append(items, v)
	}
	return items, rows.Err()
}
