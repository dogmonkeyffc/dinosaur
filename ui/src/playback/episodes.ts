import { skipFields } from './skip';
import { api } from '../lib/api';
import type { SeriesDetail } from '../lib/types';
import type { PlaybackEngine } from './engine';

async function pick(engine: PlaybackEngine) {
  const item = engine.info.item;
  try {
    const { seasons } = await api<SeriesDetail>(`/api/series/${item.series_id}`);
    if (engine.disposed) return;
    const dialog = document.createElement('dialog');
    dialog.style.cssText =
      'color:white;background:#1d2428;border:0;border-radius:16px;width:min(680px,85vw);max-height:72vh';
    const close = document.createElement('button');
    close.textContent = '关闭';
    close.style.cssText =
      'float:right;color:white;background:transparent;border:none;cursor:pointer;padding:8px';
    close.onclick = () => dialog.close();
    dialog.append(close, skipFields(item.series_id!));
    dialog.onclose = () => dialog.remove();
    dialog.onkeydown = (event) => event.stopPropagation();
    dialog.onclick = (event) => event.stopPropagation();
    for (const season of seasons) {
      const heading = document.createElement('h3');
      heading.textContent = `第 ${season.number} 季`;
      const grid = document.createElement('div');
      grid.style.cssText = 'display:grid;grid-template-columns:repeat(auto-fill,minmax(100px,1fr));gap:8px';
      for (const episode of season.episodes) {
        const button = document.createElement('button');
        const active = episode.id === item.id;
        button.textContent = episode.title;
        button.title = episode.title;
        button.autofocus = active;
        button.style.cssText =
          'border:0;border-radius:8px;padding:12px;color:white;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;cursor:pointer;background:' +
          (active ? '#406a45' : '#343d43');
        button.onclick = async () => {
          dialog.close();
          if (active) return;
          await engine.persist(true);
          if (!engine.disposed) engine.callbacks.next(episode.id);
        };
        grid.append(button);
      }
      dialog.append(heading, grid);
    }
    engine.root.append(dialog);
    dialog.showModal();
    dialog.querySelector('[autofocus]')?.scrollIntoView({ block: 'center' });
  } catch {
    if (!engine.disposed) engine.callbacks.notify('无法读取剧集');
  }
}

export function episodeControls(engine: PlaybackEngine) {
  return engine.info.item.series_id
    ? [
        {
          name: 'episodes',
          position: 'left',
          index: 14,
          html: '选集',
          click: () => pick(engine),
        },
      ]
    : [];
}
