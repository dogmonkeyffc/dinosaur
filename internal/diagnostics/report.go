package diagnostics

import "regexp"

type Report struct {
	ID       string `json:"id"`
	Client   string `json:"client"`
	Version  string `json:"version"`
	SDK      int    `json:"sdk"`
	Occurred int64  `json:"occurred"`
	Kind     string `json:"kind"`
	Cause    string `json:"cause"`
	Frame    string `json:"frame"`
	Media    int64  `json:"media"`
	Position int64  `json:"position"`
	Mode     string `json:"mode"`
	Reason   string `json:"reason"`
	Action   string `json:"action"`
	Code     int    `json:"code"`
}

var uuid = regexp.MustCompile("^[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}$")
var version = regexp.MustCompile(`^[0-9]{1,5}(\.[0-9]{1,5}){0,3}$`)
var cause = regexp.MustCompile("^[A-Za-z0-9_$>]{0,220}$")
var frame = regexp.MustCompile("^[A-Za-z0-9_$.:<>-]{0,160}$")

func (r Report) Valid() bool {
	if !uuid.MatchString(r.ID) || !version.MatchString(r.Version) || !cause.MatchString(r.Cause) || !frame.MatchString(r.Frame) ||
		(r.Client != "mobile" && r.Client != "tv") || r.SDK < 1 || r.SDK > 999 || r.Occurred < 1 || r.Occurred > 4102444800 {
		return false
	}
	if r.Kind == "crash" {
		return r.Media == 0 && r.Position == 0 && r.Mode == "" && r.Reason == "" && r.Action == "" && r.Code == 0
	}
	return r.Kind == "playback" && r.Media > 0 && r.Position >= 0 && r.Position <= 86400000 && r.Code >= 0 && r.Code <= 999999 &&
		(r.Mode == "direct" || r.Mode == "remux" || r.Mode == "transcode") &&
		(r.Reason == "READ" || r.Reason == "VIDEO" || r.Reason == "AUDIO" || r.Reason == "CONTAINER" || r.Reason == "UNKNOWN") &&
		(r.Action == "RETRY" || r.Action == "STOP" || r.Action == "REMUX" || r.Action == "COMPATIBLE")
}
