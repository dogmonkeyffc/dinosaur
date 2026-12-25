import { Button, Dialog, DialogTitle, DialogContent, DialogActions } from '@mui/material';
import { useState } from 'react';
import { useResource } from '../lib/hooks';
import { ErrorMessage, Loading } from '../components/common';

type Period = { period: string; files: number; finished: number; seconds: number; favorite: string };
export function ViewingStats() {
  const [open, setOpen] = useState(false);
  const { data, error, loading } = useResource<{ items: Period[] }>(open ? '/api/me/viewing-stats' : null);
  return (
    <>
      <Button onClick={() => setOpen(true)}>观影统计</Button>
      <Dialog open={open} onClose={() => setOpen(false)} maxWidth="sm" fullWidth>
        <DialogTitle>观影统计</DialogTitle>
        <DialogContent>
          {loading && <Loading />}
          <ErrorMessage error={error} />
          {data?.items.length === 0 && '暂无播放进度'}
          {data?.items.map((p) => (
            <section key={p.period}>
              <h3>{p.period.length === 4 ? p.period + ' 年' : p.period}</h3>
              <div>
                看完 {p.finished} / {p.files} · 估算 {Math.floor(p.seconds / 3600)} 小时{' '}
                {Math.floor(p.seconds / 60) % 60} 分钟
              </div>
              <div>最常看 · {p.favorite}</div>
            </section>
          ))}
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setOpen(false)}>关闭</Button>
        </DialogActions>
      </Dialog>
    </>
  );
}
