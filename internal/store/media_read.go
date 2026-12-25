package store

import (
	"context"
	"encoding/json"
	"path/filepath"
	"strings"

	"dinosaur/internal/media"
	"dinosaur/internal/metadata"
)

const mediaFrom = ` FROM media_items m JOIN libraries l ON l.id=m.library_id LEFT JOIN movie_metadata md ON md.media_id=m.id
 LEFT JOIN tv_episodes ep ON ep.media_id=m.id LEFT JOIN tv_series ts ON ts.id=ep.series_id`
const displayTitle = `COALESCE(NULLIF(md.title,''),m.title)`
const mediaColumns = `m.id,m.library_id,l.name,m.relative_path,` + displayTitle + `,COALESCE(NULLIF(md.year,0),m.year),m.size,m.modified_ns,m.duration,m.format,m.video_codec,m.width,m.height,m.tracks_json,COALESCE(NULLIF(md.poster_key,''),m.poster_key),m.probe_error,m.missing,
 COALESCE(md.tmdb_id,0),COALESCE(md.original_title,''),COALESCE(md.overview,''),COALESCE(md.release_date,''),COALESCE(md.language,''),COALESCE(md.status,''),COALESCE(md.message,''),COALESCE(md.updated_at,0),COALESCE(md.candidates_json,'[]'),l.type,COALESCE(ep.series_id,0),COALESCE(NULLIF(json_extract(ts.metadata_json,'$.title'),''),ts.title,''),COALESCE(ep.season_number,0),COALESCE(ep.episode_number,0),COALESCE(ep.episode_end,0),COALESCE(NULLIF(md.original_language,''),json_extract(ts.metadata_json,'$.original_language'),''),COALESCE(md.bangumi_id,0),COALESCE(md.source,''),COALESCE(md.source_url,''),COALESCE(md.external_ids_json,'{}'),COALESCE(md.revision,0),COALESCE(md.aliases,'')`

func scanMedia(row interface{ Scan(...any) error }) (media.Item, error) {
	var item media.Item
	var tracks, candidates, externalIDs string
	var info metadata.Movie
	err := row.Scan(&item.ID, &item.LibraryID, &item.LibraryName, &item.RelativePath, &item.Title, &item.Year, &item.Size, &item.ModifiedNS, &item.Duration, &item.Format, &item.VideoCodec, &item.Width, &item.Height, &tracks, &item.PosterKey, &item.ProbeError, &item.Missing, &info.TMDBID, &info.OriginalTitle, &info.Overview, &info.ReleaseDate, &info.Language, &info.Status, &info.Message, &info.UpdatedAt, &candidates, &item.Type, &item.SeriesID, &item.SeriesTitle, &item.SeasonNumber, &item.EpisodeNumber, &item.EpisodeEnd, &item.OriginalLanguage, &info.BangumiID, &info.Source, &info.SourceURL, &externalIDs, &info.Version, &info.Aliases)
	if err != nil {
		return item, err
	}
	item.Filename = filepath.Base(item.RelativePath)
	if info.Status != "" {
		info.Title, info.Year, info.OriginalLanguage = item.Title, item.Year, item.OriginalLanguage
		if err := json.Unmarshal([]byte(candidates), &info.Candidates); err != nil {
			return item, err
		}
		if err := json.Unmarshal([]byte(externalIDs), &info.ExternalIDs); err != nil {
			return item, err
		}
		info.PosterKey = item.PosterKey
		item.Metadata = &info
	}
	err = json.Unmarshal([]byte(tracks), &item.Tracks)
	return item, err
}
func (s *Store) MediaByID(ctx context.Context, id int64) (media.Item, error) {
	return scanMedia(s.DB.QueryRowContext(ctx, `SELECT `+mediaColumns+mediaFrom+` WHERE m.id=? AND m.missing=0 AND `+libraryVisible("m.library_id"), id, libraryViewer(ctx)))
}
func (s *Store) MediaPage(ctx context.Context, filter media.Filter) (media.Page, error) {
	result := media.Page{Items: make([]media.Item, 0), Page: filter.Page, PageSize: filter.PageSize}
	where, args := mediaConditions(ctx, filter)
	// A read transaction keeps totals and page contents consistent during scanning.
	tx, err := s.DB.BeginTx(ctx, nil)
	if err != nil {
		return result, err
	}
	defer tx.Rollback()
	if err := tx.QueryRowContext(ctx, `SELECT count(*)`+mediaFrom+` WHERE `+where, args...).Scan(&result.Total); err != nil {
		return result, err
	}
	queryArgs := append(append([]any{}, args...), filter.ViewerID, filter.PageSize, (filter.Page-1)*filter.PageSize)
	rows, err := tx.QueryContext(ctx, `SELECT `+mediaColumns+mediaFrom+` WHERE `+where+catalogOrder+` LIMIT ? OFFSET ?`, queryArgs...)
	if err != nil {
		return result, err
	}
	for rows.Next() {
		item, err := scanMedia(rows)
		if err != nil {
			rows.Close()
			return result, err
		}
		result.Items = append(result.Items, item)
	}
	rowsErr := rows.Err()
	if err := rows.Close(); err != nil {
		return result, err
	}
	if rowsErr != nil {
		return result, rowsErr
	}
	return result, tx.Commit()
}

const catalogOrder = ` ORDER BY
 (SELECT p.updated_at FROM visible_playback_progress p WHERE p.media_id=m.id AND p.user_id=? AND (p.position>0 OR p.watched=1)) DESC,
 ` + displayTitle + ` COLLATE NOCASE,m.id`

func mediaConditions(ctx context.Context, filter media.Filter) (string, []any) {
	kind := filter.Type
	if kind == "" {
		kind = "movie"
	}
	conditions := []string{"m.missing=0", "l.type=?", libraryVisible("m.library_id")}
	args := []any{kind, libraryViewer(ctx)}
	if filter.LibraryID > 0 {
		conditions = append(conditions, "m.library_id=?")
		args = append(args, filter.LibraryID)
	}
	if filter.Query != "" {
		conditions = append(conditions, `(m.title LIKE ? ESCAPE '\' OR md.title LIKE ? ESCAPE '\' OR md.original_title LIKE ? ESCAPE '\' OR md.aliases LIKE ? ESCAPE '\')`)
		escaped := strings.NewReplacer(`\`, `\\`, `%`, `\%`, `_`, `\_`).Replace(filter.Query)
		for range 4 {
			args = append(args, "%"+escaped+"%")
		}
	}
	where := strings.Join(conditions, " AND ")
	return where, args
}

// VideoQueue snapshots the original catalog order before progress updates move watched files.
func (s *Store) VideoQueue(ctx context.Context, filter media.Filter, start int64) ([]int64, error) {
	filter.Type = "video"
	where, args := mediaConditions(ctx, filter)
	rows, err := s.DB.QueryContext(ctx, "SELECT m.id"+mediaFrom+" WHERE "+where+catalogOrder, append(args, filter.ViewerID)...)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	ids := []int64{}
	for rows.Next() {
		var id int64
		if err := rows.Scan(&id); err != nil {
			return nil, err
		}
		if id == start || len(ids) > 0 {
			ids = append(ids, id)
		}
	}
	return ids, rows.Err()
}
