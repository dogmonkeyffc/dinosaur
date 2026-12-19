import {
  Button,
  Paper,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
} from '@mui/material';
import { ErrorMessage, Loading } from '../components/common';
import { useResource } from '../lib/hooks';

interface Report {
  id: string;
  occurred: number;
  client: string;
  version: string;
  sdk: number;
  kind: string;
  media: number;
  position: number;
  mode: string;
  code: number;
  cause: string;
  reason: string;
  frame: string;
  action: string;
}
const labels: Record<string, string> = {
  direct: '直放',
  remux: '重新封装',
  transcode: '转码',
  READ: '读取',
  VIDEO: '视频',
  AUDIO: '音频',
  CONTAINER: '封装',
  UNKNOWN: '未知',
  STOP: '停止',
  RETRY: '重试',
  REMUX: '重新封装',
  COMPATIBLE: '兼容播放',
};
export function ClientErrors() {
  const { data, error, loading, reload } = useResource<{ items: Report[] }>(
    '/api/admin/client-errors',
    15000,
  );
  const items = data?.items ?? [];
  return (
    <section aria-label="终端异常">
      <div className="shelf-heading">
        <h2>终端异常</h2>
        <Button onClick={reload} disabled={loading}>
          刷新异常
        </Button>
      </div>
      <ErrorMessage error={error} />
      {loading && !data && <Loading />}
      {data && !items.length && <p>暂无终端异常</p>}
      {!!items.length && (
        <TableContainer component={Paper}>
          <Table size="small" aria-label="终端异常记录">
            <TableHead>
              <TableRow>
                {['发生时间', '终端', '媒体 / 进度', '异常', '处理动作'].map((v) => (
                  <TableCell key={v}>{v}</TableCell>
                ))}
              </TableRow>
            </TableHead>
            <TableBody>
              {items.map((r, i) => (
                <TableRow key={r.id + i}>
                  <TableCell>{new Date(r.occurred * 1000).toLocaleString()}</TableCell>
                  <TableCell>
                    {r.client === 'tv' ? '电视' : '手机 / 平板'} {r.version} · API {r.sdk}
                  </TableCell>
                  <TableCell>
                    {r.media ? `#${r.media} · ${(r.position / 1000).toFixed(1)} 秒 · ${labels[r.mode]}` : '—'}
                  </TableCell>
                  <TableCell sx={{ overflowWrap: 'anywhere', maxWidth: 420 }}>
                    {r.kind === 'crash' ? '应用崩溃' : labels[r.reason] + '异常'} {r.code || ''}
                    {r.cause && <div>{r.cause.split('>').join(' → ')}</div>}
                    {r.frame && <code>{r.frame}</code>}
                  </TableCell>
                  <TableCell>{labels[r.action] || '—'}</TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </TableContainer>
      )}
    </section>
  );
}
