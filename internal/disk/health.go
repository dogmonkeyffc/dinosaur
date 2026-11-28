package disk

import "time"

type HealthDisk struct {
	Device          string   `json:"device"`
	Model           string   `json:"model"`
	Kind            string   `json:"kind"`
	MountPoints     []string `json:"mount_points"`
	Status          string   `json:"status"`
	Temperature     *int     `json:"temperature,omitempty"`
	Reallocated     *uint64  `json:"reallocated,omitempty"`
	Pending         *uint64  `json:"pending,omitempty"`
	Uncorrectable   *uint64  `json:"uncorrectable,omitempty"`
	WearUsedPercent *int     `json:"wear_used_percent,omitempty"`
}

type HealthReport struct {
	CollectedAt *time.Time   `json:"collected_at,omitempty"`
	Disks       []HealthDisk `json:"disks"`
	Stale       bool         `json:"stale"`
}
