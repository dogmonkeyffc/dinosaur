package server

import (
	"context"
	"encoding/json"
	"errors"
	"os"
	"path/filepath"
	"testing"
	"time"

	"dinosaur/internal/disk"
)

type diskReaderFunc func(context.Context) (disk.Report, error)

func (read diskReaderFunc) Read(ctx context.Context) (disk.Report, error) { return read(ctx) }

func TestDiskUsagePermissionsAndFailures(t *testing.T) {
	s, _ := fixture(t)
	setupAdmin(t, s)
	admin := loginAs(t, s, "admin", testPassword)
	status(t, request(t, s, "POST", "/api/admin/users", map[string]string{"username": "viewer", "password": testPassword}, &admin, nil), 201)
	viewer := loginAs(t, s, "viewer", testPassword)
	path := "/api/admin/system/disks"
	reads := 0
	s.disks = diskReaderFunc(func(context.Context) (disk.Report, error) {
		reads++
		return disk.Report{Disks: []disk.Usage{{MountPoint: "/data", TotalBytes: 100, UsedBytes: 60, AvailableBytes: 30}}, Incomplete: true}, nil
	})
	status(t, request(t, s, "GET", path, nil, nil, nil), 401)
	status(t, request(t, s, "GET", path, nil, &viewer, nil), 403)
	if reads != 0 {
		t.Fatal("unauthorized requests read host disk usage")
	}
	response := request(t, s, "GET", path, nil, &admin, nil)
	status(t, response, 200)
	var report disk.Report
	if err := json.Unmarshal(response.Body.Bytes(), &report); err != nil {
		t.Fatal(err)
	}
	if len(report.Disks) != 1 || report.Disks[0].AvailableBytes != 30 || !report.Incomplete || response.Header().Get("Cache-Control") != "no-store" {
		t.Fatalf("invalid report: %+v", report)
	}
	s.disks = diskReaderFunc(func(context.Context) (disk.Report, error) { return disk.Report{}, disk.ErrUnsupported })
	status(t, request(t, s, "GET", path, nil, &admin, nil), 501)
	s.disks = diskReaderFunc(func(context.Context) (disk.Report, error) { return disk.Report{}, errors.New("mountinfo unavailable") })
	status(t, request(t, s, "GET", path, nil, &admin, nil), 500)
}

func TestDiskHealthSnapshotPermissionsAndFreshness(t *testing.T) {
	s, db := fixture(t)
	setupAdmin(t, s)
	admin := loginAs(t, s, "admin", testPassword)
	viewer := createManagedAccount(t, s, db, "disk-viewer", admin)
	who := loginAs(t, s, viewer.Username, testPassword)
	path := "/api/admin/system/disk-health"
	status(t, request(t, s, "GET", path, nil, nil, nil), 401)
	status(t, request(t, s, "GET", path, nil, &who, nil), 403)
	read := func() disk.HealthReport {
		t.Helper()
		response := request(t, s, "GET", path, nil, &admin, nil)
		status(t, response, 200)
		var report disk.HealthReport
		if err := json.Unmarshal(response.Body.Bytes(), &report); err != nil {
			t.Fatal(err)
		}
		if response.Header().Get("Cache-Control") != "no-store" {
			t.Fatal("snapshot response may be cached")
		}
		return report
	}
	if report := read(); report.CollectedAt != nil || report.Disks == nil || len(report.Disks) != 0 {
		t.Fatalf("missing snapshot: %+v", report)
	}
	write := func(collected time.Time) {
		t.Helper()
		body := `{"collected_at":"` + collected.Format(time.RFC3339) + `","disks":[{"device":"/dev/sda","status":"healthy","mount_points":["/","/boot/efi"],"pending":0},{"device":"/dev/sdb","status":"standby","mount_points":["/media"]}]}`
		if err := os.WriteFile(filepath.Join(s.config.DataDir, "disk-health.json"), []byte(body), 0600); err != nil {
			t.Fatal(err)
		}
	}
	write(time.Now().Add(-time.Hour))
	report := read()
	if !report.Stale || len(report.Disks) != 2 || len(report.Disks[0].MountPoints) != 2 ||
		report.Disks[1].Status != "standby" || report.Disks[0].Pending == nil || *report.Disks[0].Pending != 0 {
		t.Fatalf("incorrect snapshot: %+v", report)
	}
	write(time.Now())
	if read().Stale {
		t.Fatal("fresh snapshot marked stale")
	}
}
