import { Button, Card, Chip } from '@mui/material';
import { ErrorMessage, Loading } from '../components/common';
import { useResource } from '../lib/hooks';

interface HealthDisk {
  device: string;
  model: string;
  kind: string;
  mount_points: string[];
  status: string;
  temperature?: number;
  reallocated?: number;
  pending?: number;
  uncorrectable?: number;
  wear_used_percent?: number;
}

interface HealthReport {
  collected_at?: string;
  disks: HealthDisk[];
  stale: boolean;
}

function diskStatus(status: string) {
  switch (status) {
    case 'healthy':
      return { label: '正常', color: 'success' } as const;
    case 'warning':
      return { label: '有异常指标', color: 'warning' } as const;
    case 'failing':
      return { label: 'SMART 告警', color: 'error' } as const;
    case 'standby':
      return { label: '休眠', color: 'default' } as const;
    default:
      return { label: '未采集', color: 'default' } as const;
  }
}

export function DiskHealth() {
  const { data, loading, error, reload } = useResource<HealthReport>('/api/admin/system/disk-health');
  const collected = data?.collected_at;
  return (
    <section className="disk-health" aria-labelledby="disk-health-title">
      <div className="disk-section-heading">
        <h2 id="disk-health-title">硬盘健康</h2>
        <Button variant="outlined" disabled={loading} onClick={reload}>
          {loading ? '读取中…' : '刷新'}
        </Button>
      </div>
      <ErrorMessage error={error} />
      {loading && !data && <Loading />}
      {collected && !error && (
        <p className="muted" role="status">
          采集于 <time dateTime={collected}>{new Date(collected).toLocaleString('zh-CN')}</time>
          {data?.stale && ' · 数据已过期'}
        </p>
      )}
      {!loading && !error && data && !data.disks.length && (
        <p className="muted" role="status">{collected ? '未检测到物理硬盘' : '尚未采集硬盘健康数据'}</p>
      )}
      <div className="disk-grid" aria-busy={loading}>
        {!error && data?.disks.map((disk) => <DiskHealthCard key={disk.device} disk={disk} />)}
      </div>
    </section>
  );
}

function DiskHealthCard({ disk }: { disk: HealthDisk }) {
  const state = diskStatus(disk.status);
  return (
    <Card component="article" className="disk-card">
      <div className="disk-heading">
        <h3>{disk.model || disk.device}</h3>
        <Chip label={state.label} color={state.color} size="small" />
      </div>
      <p className="muted">{[disk.device, disk.kind.toUpperCase()].filter(Boolean).join(' · ')}</p>
      <dl className="disk-health-facts">
        <dt>挂载点</dt>
        <dd>{disk.mount_points.length ? disk.mount_points.join(' · ') : '未挂载'}</dd>
        <dt>温度</dt>
        <dd>{disk.temperature === undefined ? '—' : `${disk.temperature} °C`}</dd>
        {disk.reallocated !== undefined && <><dt>重映射计数</dt><dd>{disk.reallocated}</dd></>}
        {disk.pending !== undefined && <><dt>待处理扇区</dt><dd>{disk.pending}</dd></>}
        {disk.uncorrectable !== undefined && <><dt>不可校正扇区</dt><dd>{disk.uncorrectable}</dd></>}
        {disk.wear_used_percent !== undefined && <><dt>已用耐久度</dt><dd>{disk.wear_used_percent}%</dd></>}
      </dl>
    </Card>
  );
}
