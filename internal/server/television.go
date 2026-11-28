package server

import (
	"database/sql"
	"errors"
	"net/http"
	"strconv"

	"dinosaur/internal/television"
)

func (s *Server) mountTelevision(mux *http.ServeMux) {
	s.mountWorks(mux)
	mux.Handle("GET /api/series", s.require(false, http.HandlerFunc(s.listSeries)))
	mux.Handle("GET /api/series/{id}", s.require(false, http.HandlerFunc(s.seriesDetail)))
	mux.Handle("GET /api/series/{id}/poster", s.require(false, http.HandlerFunc(s.seriesPoster)))
	mux.Handle("GET /api/series/{id}/seasons/{number}/poster", s.require(false, http.HandlerFunc(s.seasonPoster)))
}

func setSeriesPoster(item *television.Series) {
	item.PosterURL = seriesPosterURL(item.ID, item.PosterKey)
}

func seriesPosterURL(id int64, key string) string {
	if id > 0 && validPosterKey(key) {
		return "/api/series/" + strconv.FormatInt(id, 10) + "/poster?v=" + key
	}
	return ""
}

func (s *Server) listSeries(w http.ResponseWriter, r *http.Request) {
	filter, ok := mediaFilter(w, r)
	if !ok {
		return
	}
	var page television.Page
	var err error
	if r.URL.Query().Get("raw") == "1" {
		page, err = s.store.RawSeriesPage(r.Context(), filter, current(r).user.ID)
	} else {
		page, err = s.store.SeriesPage(r.Context(), filter, current(r).user.ID)
	}
	if err != nil {
		s.internal(w, r, err)
		return
	}
	for i := range page.Items {
		setSeriesPoster(&page.Items[i])
	}
	writeJSON(w, 200, page)
}

func (s *Server) seriesDetail(w http.ResponseWriter, r *http.Request) {
	id, ok := libraryID(w, r)
	if !ok {
		return
	}
	item, err := s.store.SeriesByID(r.Context(), id)
	if s.seriesError(w, r, err) {
		return
	}
	episodes, err := s.store.SeriesEpisodes(r.Context(), id, current(r).user.ID)
	if err != nil {
		s.internal(w, r, err)
		return
	}
	setSeriesPoster(&item)
	covers, err := s.store.SeriesSeasonCovers(r.Context(), id)
	if err != nil {
		s.internal(w, r, err)
		return
	}
	result := television.Detail{Series: item, Folders: television.EpisodeFolders(episodes), Seasons: []television.Season{}}
	for i := range episodes {
		setPosterURL(&episodes[i])
		if episodes[i].Watched {
			result.Series.WatchedCount++
		}
		number := episodes[i].SeasonNumber
		if len(result.Seasons) == 0 || result.Seasons[len(result.Seasons)-1].Number != number {
			season := television.Season{Number: number}
			if key := covers[number]; validPosterKey(key) {
				season.PosterURL = r.URL.Path + "/seasons/" + strconv.Itoa(number) + "/poster?v=" + key
			}
			result.Seasons = append(result.Seasons, season)
		}
		season := &result.Seasons[len(result.Seasons)-1]
		season.Episodes = append(season.Episodes, episodes[i])
	}
	result.Resume = television.ResumeEpisode(episodes)
	if item.WorkID != 0 {
		detail, err := s.store.WorkByID(r.Context(), item.WorkID, current(r).user.ID)
		if s.workError(w, r, err) {
			return
		}
		setWorkPosters(&detail)
		result.Work = &detail.Work
	}
	writeJSON(w, 200, result)
}

func (s *Server) seriesPoster(w http.ResponseWriter, r *http.Request) {
	id, ok := libraryID(w, r)
	if !ok {
		return
	}
	item, err := s.store.SeriesByID(r.Context(), id)
	if s.seriesError(w, r, err) {
		return
	}
	s.servePoster(w, r, item.PosterKey)
}

func (s *Server) seasonPoster(w http.ResponseWriter, r *http.Request) {
	id, ok := libraryID(w, r)
	if !ok {
		return
	}
	number, err := strconv.Atoi(r.PathValue("number"))
	if err != nil || number < 0 {
		fail(w, 400, "invalid_season", "invalid season number")
		return
	}
	covers, err := s.store.SeriesSeasonCovers(r.Context(), id)
	if err != nil {
		s.internal(w, r, err)
		return
	}
	s.servePoster(w, r, covers[number])
}

func (s *Server) seriesError(w http.ResponseWriter, r *http.Request, err error) bool {
	if err == nil {
		return false
	}
	if errors.Is(err, sql.ErrNoRows) {
		fail(w, 404, "not_found", "series not found")
	} else {
		s.internal(w, r, err)
	}
	return true
}
