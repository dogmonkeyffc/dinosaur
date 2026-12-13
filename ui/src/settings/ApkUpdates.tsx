import { useState } from 'react';
import { Button, Card, LinearProgress, Stack, TextField } from '@mui/material';
import { api } from '../lib/api';
import { useResource } from '../lib/hooks';

interface Release {
  client: 'tv' | 'mobile';
  version: string;
  code: number;
}
interface Credential {
  token: string;
  expires_at: string;
}
const endpoint = '/api/admin/apks';

export function ApkUpdates() {
  const tv = useResource<Release>('/api/apks/tv');
  const mobile = useResource<Release>('/api/apks/mobile');
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const [credential, setCredential] = useState<Credential>();

  async function run(action: () => Promise<string>) {
    setBusy(true);
    setMessage('');
    try {
      setMessage(await action());
    } catch (error) {
      setMessage(error instanceof Error ? error.message : '操作失败');
    } finally {
      setBusy(false);
    }
  }

  function upload(file: File) {
    if (!window.confirm('发布 ' + file.name + '？')) return;
    void run(async () => {
      if (file.size > 128 * 1024 * 1024) throw new Error('安装包不能超过 128 MiB。');
      const release = await api<Release>(endpoint, { method: 'POST', body: file });
      (release.client === 'tv' ? tv : mobile).reload();
      return (release.client === 'tv' ? '电视版' : '手机版') + ' ' + release.version + ' 已发布';
    });
  }

  function token(create: boolean) {
    if (!window.confirm(create ? '生成上传 PAT？旧令牌将立即失效。' : '撤销上传 PAT？')) return;
    void run(async () => {
      const next = await api<Credential>(endpoint + '/token', { method: create ? 'POST' : 'DELETE' });
      setCredential(next);
      return create ? '令牌仅显示一次' : '已撤销上传 PAT';
    });
  }

  return (
    <>
      <h2>应用更新</h2>
      <Card variant="outlined">
        <Stack spacing={2} sx={{ p: 2 }}>
          <Stack direction="row" spacing={3}>
            {[tv, mobile].map(({ data, error, loading }, i) => (
              <span key={i}>
                {i ? '手机版' : '电视版'}{' '}
                {loading ? '读取中…' : error ? '读取失败' : data?.version || '未发布'}
              </span>
            ))}
          </Stack>
          <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 1 }}>
            <Button component="label" variant="contained" disabled={busy}>
              上传 APK
              <input
                hidden
                type="file"
                accept=".apk"
                disabled={busy}
                onChange={(event) => {
                  const file = event.target.files?.[0];
                  event.target.value = '';
                  if (file) upload(file);
                }}
              />
            </Button>
            <Button disabled={busy} onClick={() => token(true)}>
              生成上传 PAT
            </Button>
            <Button disabled={busy} onClick={() => token(false)}>
              撤销上传 PAT
            </Button>
          </Stack>
          {busy && <LinearProgress />}
          {message && <span role="status">{message}</span>}
          {credential && (
            <Stack direction="row" spacing={1}>
              <TextField
                fullWidth
                label={'上传 PAT · 有效至 ' + new Date(credential.expires_at).toLocaleDateString()}
                value={credential.token}
                slotProps={{ input: { readOnly: true } }}
                onFocus={(e) => e.target.select()}
              />
              <Button onClick={() => setCredential(undefined)}>关闭</Button>
            </Stack>
          )}
        </Stack>
      </Card>
    </>
  );
}
