package local

import (
	"encoding/json"
	"errors"
	"io"
	"os"
	"path/filepath"
	"time"

	"dinosaur/internal/disk"
)

// DiskHealth reads the last snapshot without running any privileged command.
func DiskHealth(dataDir string, now time.Time) (disk.HealthReport, error) {
	report := disk.HealthReport{Disks: []disk.HealthDisk{}}
	file, err := os.Open(filepath.Join(dataDir, "disk-health.json"))
	if errors.Is(err, os.ErrNotExist) {
		return report, nil
	}
	if err != nil {
		return report, err
	}
	defer file.Close()
	const limit = 1 << 20
	body, err := io.ReadAll(io.LimitReader(file, limit+1))
	if err != nil {
		return report, err
	}
	if len(body) > limit {
		return report, errors.New("disk health snapshot exceeds 1 MiB")
	}
	if err := json.Unmarshal(body, &report); err != nil {
		return report, err
	}
	if report.CollectedAt == nil || report.CollectedAt.IsZero() || report.Disks == nil {
		return report, errors.New("invalid disk health snapshot")
	}
	report.Stale = now.Sub(*report.CollectedAt) > 45*time.Minute
	return report, nil
}
