import { useState } from 'react';
import { Button, Card, Slider, Stack } from '@mui/material';
import { ErrorMessage, Loading } from '../components/common';
import { api } from '../lib/api';
import { useAction, useResource } from '../lib/hooks';

type Settings = { scale_percent: number };

export function TVSubtitles() {
  const { data, loading, error, reload } = useResource<Settings>('/api/playback/tv-subtitles');
  const action = useAction();
  const [draft, setDraft] = useState<number>();
  const [saved, setSaved] = useState<number>();
  const current = saved ?? data?.scale_percent;
  const value = draft ?? current;
  function change(next: number) {
    action.clearError();
    setDraft(next);
  }
  function save() {
    if (value === undefined) return;
    action.run(async () => {
      const result = await api<Settings>('/api/admin/system/tv-subtitles', {
        method: 'PUT',
        body: { scale_percent: value },
      });
      setSaved(result.scale_percent);
      setDraft(undefined);
    });
  }
  return (
    <>
      <h2>电视字幕大小</h2>
      <Card variant="outlined" sx={{ p: 2 }}>
        {loading && <Loading />}
        <ErrorMessage error={error || action.error} />
        {error && <Button onClick={reload}>重试</Button>}
        {value !== undefined && (
          <Stack spacing={2}>
            <div
              aria-hidden="true"
              style={{
                background: '#172024',
                borderRadius: 6,
                color: 'white',
                display: 'grid',
                placeItems: 'center',
                minHeight: 96,
                fontSize: value * 0.16,
                textShadow: '0 2px 4px black',
              }}
            >
              字幕预览
            </div>
            <Stack direction="row" spacing={3} sx={{ alignItems: 'center', px: 1 }}>
              <Slider
                aria-label="电视字幕大小"
                min={75}
                max={250}
                step={5}
                value={value}
                getAriaValueText={(n) => n + '%'}
                disabled={action.busy}
                onChange={(_, next) => {
                  if (typeof next === 'number') change(next);
                }}
              />
              <output>{value}%</output>
            </Stack>
            <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
              <Button variant="contained" disabled={action.busy || current === value} onClick={save}>
                {action.busy ? '保存中…' : '保存'}
              </Button>
              <Button disabled={action.busy || value === 200} onClick={() => change(200)}>
                恢复默认
              </Button>
              {saved !== undefined && draft === undefined && <span role="status">已保存</span>}
            </Stack>
          </Stack>
        )}
      </Card>
    </>
  );
}
