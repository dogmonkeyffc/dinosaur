import { Button, Card, MenuItem, TextField } from '@mui/material';
import { useState } from 'react';
import { ErrorMessage, Loading } from '../components/common';
import { useResource, useAction } from '../lib/hooks';
import { api } from '../lib/api';
import type { User } from '../lib/types';

interface Terminal {
  id: string;
  name: string;
  username: string;
  user_id: number;
  online: boolean;
  pending?: string;
}

const endpoint = '/api/admin/terminals';

export function TerminalAccounts() {
  const devices = useResource<{ devices: Terminal[] }>(endpoint + '?all=1', 5000);
  const users = useResource<{ users: (User & { disabled: boolean })[] }>('/api/admin/users', 15000);
  const [choices, setChoices] = useState<Record<string, number>>({});
  const action = useAction();
  return (
    <Card component="section" className="account-card device-card">
      <div className="device-card-heading">
        <h2>终端账号</h2>
        <Button
          onClick={() => {
            devices.reload();
            users.reload();
          }}
        >
          刷新
        </Button>
      </div>
      <ErrorMessage error={devices.error || users.error || action.error} />
      {devices.loading && !devices.data && <Loading />}
      {devices.data?.devices.length === 0 && <p role="status">暂无已登录终端</p>}
      <ul className="device-list">
        {devices.data?.devices.map((device) => {
          const available =
            users.data?.users.filter(
              (user) => !user.disabled && user.role === 'user' && user.id !== device.user_id,
            ) || [];
          const target = available.find((user) => user.id === choices[device.id]);
          const name = device.name + ' · ' + device.id.slice(-6);
          return (
            <li key={device.id} style={{ flexWrap: 'wrap', gap: 12 }}>
              <div>
                <strong>{name}</strong>
                <span>
                  {device.username}
                  {device.online ? ' · 在线' : ' · 离线'}
                  {device.pending && ' → ' + device.pending + '（等待终端接收）'}
                </span>
              </div>
              <TextField
                select
                size="small"
                label="切换到"
                value={target?.id || ''}
                sx={{ minWidth: 150 }}
                disabled={!device.online || !!device.pending || !available.length || action.busy}
                onChange={(event) => setChoices({ ...choices, [device.id]: Number(event.target.value) })}
              >
                {available.map((user) => (
                  <MenuItem key={user.id} value={user.id}>
                    {user.username}
                  </MenuItem>
                ))}
              </TextField>
              <Button
                disabled={!device.online || !target || !!device.pending || action.busy}
                onClick={() => {
                  if (
                    !target ||
                    !window.confirm(
                      '将 ' +
                        name +
                        ' 从 ' +
                        device.username +
                        ' 切换到 ' +
                        target.username +
                        '？当前播放将停止。',
                    )
                  )
                    return;
                  action.run(async () => {
                    await api(endpoint + '/' + device.id + '/switch', {
                      method: 'POST',
                      body: { current_user_id: device.user_id, user_id: target.id },
                    });
                    setChoices({ ...choices, [device.id]: 0 });
                    devices.reload();
                  });
                }}
              >
                切换账号
              </Button>
              <Button
                color="error"
                disabled={action.busy}
                onClick={() => {
                  if (!window.confirm(`撤销 ${name} 上 ${device.username} 的登录？`)) return;
                  action.run(async () => {
                    await api(endpoint + '/' + device.id + '/revoke', {
                      method: 'POST',
                      body: { current_user_id: device.user_id },
                    });
                    devices.reload();
                  });
                }}
              >
                撤销登录
              </Button>
            </li>
          );
        })}
      </ul>
    </Card>
  );
}
