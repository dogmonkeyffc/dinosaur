package playback

type TVSubtitles struct {
	ScalePercent int `json:"scale_percent"`
}

func (s TVSubtitles) Valid() bool {
	return s.ScalePercent >= 75 && s.ScalePercent <= 250
}
