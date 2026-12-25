import { playbackRecovery } from './recovery';
import { autoSkip } from './skip';
import type { PlaybackEngine } from './engine';
import { clearSubtitles, refreshSubtitle } from './subtitles';
import { syncAutoResolution } from './option-menu';

export function bindEvents(engine: PlaybackEngine) {
  const { video, art, callbacks } = engine;
  let touch = false;
  const retry = playbackRecovery(engine);
  const skip = autoSkip(engine);
  art.events.proxy(engine.root, 'pointerdown', (event) => {
    touch = (event as PointerEvent).pointerType !== 'mouse';
  });
  art.events.proxy(engine.root, 'click', () => {
    // Touch clicks can leave Artplayer's synthetic mouse hover on the toolbar.
    if (touch) art.controls.isHover = false;
  });
  art.events.proxy(document, 'fullscreenchange', () => {
    // Fullscreen changes the toolbar bounds, invalidating the old hover state.
    art.controls.isHover = false;
  });
  const bind = (event: string, handler: () => void) => art.events.proxy(video, event, handler);
  for (const event of ['loadedmetadata', 'resize', 'emptied']) bind(event, () => syncAutoResolution(engine));
  bind('timeupdate', () => {
    if (engine.ready && !engine.loading) engine.savedPosition = engine.position();
    refreshSubtitle(engine);
    skip();
  });
  bind('playing', () => {
    clearTimeout(engine.pauseTimer);
    callbacks.status('正在播放');
  });
  bind('waiting', () => callbacks.status('正在缓冲…'));
  bind('pause', () => {
    if (engine.disposed || engine.loading || engine.released) return;
    callbacks.status('已暂停');
    engine.persist();
    clearTimeout(engine.pauseTimer);
    if (engine.info.plan.mode !== 'direct')
      engine.pauseTimer = window.setTimeout(() => {
        if (!video.paused || engine.disposed) return;
        engine.savedPosition = engine.position();
        engine.released = true;
        engine.ready = false;
        engine.metrics.finish();
        clearSubtitles(engine);
        video.removeAttribute('src');
        video.load();
      }, 15000);
  });
  bind('ended', () => {
    if (engine.disposed) return;
    const position = engine.position();
    const duration = engine.info.item.duration;
    if (duration > 0 && duration - position < 5) {
      engine.savedPosition = duration;
      if (engine.info.next_episode) engine.next(true);
      else engine.persist(true, true);
      engine.ready = false;
      callbacks.status('播放结束');
    } else {
      if (retry()) return;
      engine.persist(true);
      engine.savedPosition = position;
      engine.ready = false;
      callbacks.status('播放已中断');
      callbacks.error('视频流提前结束，可以重试兼容模式继续观看。');
    }
  });
  bind('error', () => {
    if (engine.disposed || !video.getAttribute('src') || engine.sourceRequest) return;
    const code = video.error?.code;
    if (code === MediaError.MEDIA_ERR_ABORTED) return;
    const decode = code === MediaError.MEDIA_ERR_DECODE || code === MediaError.MEDIA_ERR_SRC_NOT_SUPPORTED;
    if (!retry(decode)) callbacks.error('播放恢复失败，请检查网络或重试兼容模式。');
  });
  art.events.proxy(window, 'pagehide', () => engine.persist(true));
  art.events.proxy(document, 'keydown', (event) => {
    if ((event as KeyboardEvent).key === 'Escape' && !event.defaultPrevented && !document.fullscreenElement)
      callbacks.back();
  });
}
