import { Button } from '@mui/material';
import { useToast } from '../components/Toast';
import { api } from '../lib/api';
import { message } from '../lib/errors';
import type { PlaybackEngine } from './engine';

const windows = /Windows/i.test(navigator.userAgent);

async function launch(id: number, notify: (text: string) => void, pause?: () => void) {
  try {
    const path = `/api/playback/${id}/external`;
    const { ticket } = await api<{ ticket: string }>(path, { method: 'POST' });
    const url = new URL(path, location.origin);
    url.searchParams.set('ticket', ticket);
    location.href = 'potplayer://' + url.href;
    pause?.();
    notify('请在浏览器中允许打开 PotPlayer');
  } catch (error) {
    notify(message(error));
  }
}

export function PotPlayer({ id }: { id: number }) {
  const notify = useToast();
  return windows ? <Button onClick={() => launch(id, notify)}>用 PotPlayer 打开</Button> : null;
}

export function potControls(player: PlaybackEngine) {
  if (!windows) return [];
  return [
    {
      name: 'potplayer',
      position: 'right',
      index: 1,
      html: 'PotPlayer',
      tooltip: '用 PotPlayer 打开',
      click: () =>
        launch(
          player.info.item.id,
          (text) => {
            player.art.notice.show = text;
          },
          () => player.video.pause(),
        ),
    },
  ];
}
