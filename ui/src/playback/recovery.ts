import type { PlaybackEngine } from './engine';

export function playbackRecovery(engine: PlaybackEngine) {
  let attempts = 0;
  let last = -1;
  let pending = false;
  let fallback = false;
  const { art, video, callbacks } = engine;
  const retry = (decode = false) => {
    if (engine.disposed || engine.sourceRequest || pending) return true;
    const position = engine.position();
    if (position - last > 30) attempts = 0;
    last = position;
    if (decode) {
      if (fallback || engine.info.plan.mode === 'transcode' || engine.mode === 'original') return false;
      fallback = true;
      callbacks.status('正在切换到兼容播放…');
      void engine.changeSource({ mode: 'compatible' });
      return true;
    }
    if (attempts >= 3) return false;
    const src = video.src;
    const count = ++attempts;
    pending = true;
    callbacks.status(navigator.onLine ? '正在重新连接…' : '等待网络恢复');
    const reconnect = () => {
      pending = false;
      if (
        engine.disposed ||
        engine.sourceRequest ||
        engine.released ||
        video.src !== src ||
        engine.seekTarget != null
      )
        return;
      if (!video.error && !video.ended && engine.position() > position + 0.25) return;
      engine.start(position);
    };
    window.setTimeout(
      () => {
        if (engine.disposed) return;
        if (navigator.onLine) reconnect();
        else {
          const online = () => {
            if (!pending) return;
            window.removeEventListener('online', online);
            reconnect();
          };
          art.events.proxy(window, 'online', online);
        }
      },
      750 * 2 ** (count - 1),
    );
    return true;
  };
  return retry;
}
