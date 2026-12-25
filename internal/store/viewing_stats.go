package store

import "context"

type ViewingPeriod struct {
	Period   string `json:"period"`
	Files    int    `json:"files"`
	Finished int    `json:"finished"`
	Seconds  int64  `json:"seconds"`
	Favorite string `json:"favorite"`
}

// Each file contributes once, in the period of its latest progress update.
func (s *Store) ViewingStats(ctx context.Context, user int64) ([]ViewingPeriod, error) {
	rows, err := s.DB.QueryContext(ctx, `WITH records AS (
 SELECT strftime('%Y-%m',p.updated_at,'unixepoch','+8 hours') month,l.name library,
 p.watched done,CASE WHEN p.watched THEN m.duration ELSE p.position END seconds
 FROM visible_playback_progress p JOIN media_items m ON m.id=p.media_id JOIN libraries l ON l.id=m.library_id
 WHERE p.user_id=? AND m.missing=0 AND (p.watched OR p.position>0) AND `+libraryVisible("m.library_id")+`
 ), periods AS (
 SELECT month period,* FROM records UNION ALL SELECT substr(month,1,4),* FROM records
 ), ranked AS (
 SELECT period,library,count(*) files,sum(done) finished,sum(seconds) duration,
 row_number() OVER (PARTITION BY period ORDER BY sum(seconds) DESC,library) rank
 FROM periods GROUP BY period,library
 )
 SELECT period,sum(files),sum(finished),cast(sum(duration) AS integer),max(CASE WHEN rank=1 THEN library END)
 FROM ranked GROUP BY period ORDER BY substr(period,1,4) DESC,length(period),period DESC`, user, libraryViewer(ctx))
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	result := []ViewingPeriod{}
	for rows.Next() {
		var p ViewingPeriod
		if err = rows.Scan(&p.Period, &p.Files, &p.Finished, &p.Seconds, &p.Favorite); err != nil {
			return nil, err
		}
		result = append(result, p)
	}
	return result, rows.Err()
}
