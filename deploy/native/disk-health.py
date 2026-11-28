"""Collect Linux disk SMART readings for Dinosaur's read-only status page."""
import argparse
from datetime import datetime, timezone
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile


def json_command(command, timeout):
    result = subprocess.run(command, capture_output=True, text=True, timeout=timeout,
                            encoding="utf-8", errors="replace", env={**os.environ, "LC_ALL": "C"})
    return result.returncode, json.loads(result.stdout)


def block_devices():
    code, listing = json_command(
        ["/usr/bin/lsblk", "--json", "--output", "NAME,KNAME,TYPE,MAJ:MIN,ROTA,MODEL"], 10
    )
    if code != 0:
        raise RuntimeError("lsblk failed")
    mounts = {}
    for line in Path("/proc/self/mountinfo").read_text().splitlines():
        fields = line.split()
        mount = re.sub(r"\\([0-7]{3})", lambda match: chr(int(match[1], 8)), fields[4])
        mounts.setdefault(fields[2], set()).add(mount)

    def mount_points(node):
        points = set(mounts.get(node["maj:min"], ()))
        for child in node.get("children", []):
            points.update(mount_points(child))
        return points

    for node in listing["blockdevices"]:
        name = node["kname"]
        if node["type"] == "disk" and re.fullmatch(r"[a-zA-Z0-9_.-]+", name):
            yield {
                "device": "/dev/" + name,
                "model": (node.get("model") or "").strip(),
                "kind": {True: "hdd", False: "ssd"}.get(node.get("rota"), ""),
                "mount_points": sorted(mount_points(node)),
            }


def read_metrics(info):
    metrics = {}
    nvme = info.get("nvme_smart_health_information_log", {})
    temperature = info.get("temperature", {}).get("current", nvme.get("temperature"))
    if isinstance(temperature, int) and -50 <= temperature <= 150:
        metrics["temperature"] = temperature
    attributes = {item.get("name"): item for item in info.get("ata_smart_attributes", {}).get("table", [])}
    for attr, metric in (
        ("Reallocated_Sector_Ct", "reallocated"),
        ("Current_Pending_Sector", "pending"),
        ("Offline_Uncorrectable", "uncorrectable"),
    ):
        value = attributes.get(attr, {}).get("raw", {}).get("value")
        if isinstance(value, int) and value >= 0:
            metrics[metric] = value
    used = nvme.get("percentage_used", info.get("scsi_percentage_used_endurance_indicator"))
    remaining = attributes.get("Media_Wearout_Indicator", {}).get("value")
    if isinstance(used, int) and 0 <= used <= 255:
        metrics["wear_used_percent"] = used
    elif isinstance(remaining, int) and 0 <= remaining <= 100:
        metrics["wear_used_percent"] = 100 - remaining
    return metrics


def collect(device, command):
    device["status"] = "unavailable"
    try:
        code, info = json_command([*command, "-j", "-a", "-n", "standby,3", device["device"]], 12)
    except (OSError, ValueError, subprocess.TimeoutExpired):
        return device
    if code == 3:
        device["status"] = "standby"
        return device
    if code < 0 or code & 3:
        return device
    device["model"] = info.get("model_name") or device["model"]
    metrics = read_metrics(info)
    device.update(metrics)
    passed = info.get("smart_status", {}).get("passed")
    if passed is False or code & 8:
        device["status"] = "failing"
    elif code & 48 or any(metrics.get(k, 0) for k in ("reallocated", "pending", "uncorrectable")) or (
        metrics.get("wear_used_percent", 0) >= 100
    ):
        device["status"] = "warning"
    elif passed is True and not code & 4:
        device["status"] = "healthy"
    return device


def write_snapshot(destination, report):
    with tempfile.NamedTemporaryFile(mode="w", encoding="utf-8", dir=destination.parent,
                                     prefix=".disk-health-", delete=False) as tmp:
        stage = Path(tmp.name)
        try:
            json.dump(report, tmp)
            tmp.flush()
            os.fsync(tmp.fileno())
            stage.chmod(0o400)
            stage.replace(destination)
        finally:
            if stage.exists():
                stage.unlink()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    command = ["/usr/sbin/smartctl"]
    if os.geteuid() != 0:
        command = ["/usr/bin/sudo", "-n", *command]
    devices = [collect(device, command) for device in block_devices()]
    report = {"collected_at": datetime.now(timezone.utc).isoformat(timespec="seconds"), "disks": devices}
    write_snapshot(args.output, report)


if __name__ == "__main__":
    main()
