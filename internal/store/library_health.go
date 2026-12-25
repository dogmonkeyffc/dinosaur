package store

import "context"

type LibraryFinding struct {
	Library string `json:"library"`
	File    string `json:"file"`
	Issue   string `json:"issue"`
}

// Inspect scan results without reading or modifying the original media.
func (s *Store) LibraryHealth(ctx context.Context) ([]LibraryFinding, error) {
	rows, err := s.DB.QueryContext(ctx, `WITH files AS (
 SELECT l.name library,l.type kind,m.relative_path file,m.size,m.missing,m.probe_error,m.tracks_json,
 md.status,ts.metadata_json,ep.series_id,ep.season_number,ep.episode_number,
 max(ep.episode_end) OVER (PARTITION BY ep.series_id,ep.season_number,m.missing ORDER BY ep.episode_number,m.id ROWS BETWEEN UNBOUNDED PRECEDING AND 1 PRECEDING) previous,
 count(*) OVER (PARTITION BY l.id,m.missing,m.size,m.duration,m.video_codec) copies
 `+mediaFrom+` WHERE `+libraryVisible("m.library_id")+`
 ), findings AS (
 SELECT library,file,'文件失效' issue FROM files WHERE missing=1
 UNION ALL SELECT library,file,'探测失败或空文件' FROM files WHERE missing=0 AND (probe_error=1 OR size=0)
 UNION ALL SELECT library,file,'疑似重复（大小、时长和编码相同）' FROM files WHERE copies>1 AND size>0 AND missing=0
 UNION ALL SELECT library,file,printf('第 %d 季缺第 %d 至 %d 集',season_number,coalesce(previous,0)+1,episode_number-1)
 FROM files WHERE missing=0 AND season_number>0 AND episode_number>coalesce(previous,0)+1
 UNION ALL SELECT library,file,'未检测到内嵌字幕' FROM files WHERE missing=0 AND kind!='video' AND NOT EXISTS
 (SELECT 1 FROM json_each(files.tracks_json) WHERE json_extract(value,'$.type')='subtitle')
 UNION ALL SELECT library,file,'元数据未匹配' FROM files WHERE missing=0 AND
 ((kind='movie' AND coalesce(status,'')!='matched') OR (kind='tv' AND coalesce(json_extract(metadata_json,'$.status'),'')!='matched'))
 ) SELECT library,file,issue FROM findings ORDER BY library,issue,file`, libraryViewer(ctx))
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	items := []LibraryFinding{}
	for rows.Next() {
		var item LibraryFinding
		if err := rows.Scan(&item.Library, &item.File, &item.Issue); err != nil {
			return nil, err
		}
		items = append(items, item)
	}
	return items, rows.Err()
}
