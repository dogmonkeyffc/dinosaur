import type { PlaybackEngine } from './engine';

const nativeTime = Object.getOwnPropertyDescriptor(HTMLMediaElement.prototype, 'currentTime')!;
const nativeBuffered = Object.getOwnPropertyDescriptor(HTMLMediaElement.prototype, 'buffered')!;
const nativePlay = HTMLMediaElement.prototype.play;
export const currentTime = (video: HTMLVideoElement) => Number(nativeTime.get!.call(video));
export const buffered = (video: HTMLVideoElement) => nativeBuffered.get!.call(video) as TimeRanges;
export const setCurrentTime = (video: HTMLVideoElement, value: number) => nativeTime.set!.call(video, value);

export function createTimelineVideo(engine: PlaybackEngine) {
  const element = document.createElement('video');
  element.id = 'player-video';
  element.setAttribute('aria-label', '媒体视频');
  Object.defineProperties(element, {
    duration: { get: () => engine.info.item.duration },
    currentTime: {
      get: () => engine.seekTarget ?? engine.position(),
      set: (value: number) => engine.seek(value),
    },
    buffered: {
      get: () => {
        const ranges = nativeBuffered.get!.call(element) as TimeRanges;
        const offset = engine.offset;
        return {
          length: ranges.length,
          start: (index: number) => ranges.start(index) + offset,
          end: (index: number) => ranges.end(index) + offset,
        };
      },
    },
  });
  element.play = () => {
    if (engine.released || element.error || element.ended) {
      engine.start(element.ended ? 0 : engine.position());
      return Promise.resolve();
    }
    return nativePlay.call(element);
  };
  return element;
}

// Reuse a buffered segment without restarting an FFmpeg process on every small seek.
export function canSeek(engine: PlaybackEngine, target: number) {
  if (engine.info.plan.mode === 'direct') return true;
  const local = target - engine.offset;
  if (local < 0 || engine.released || engine.loading) return false;
  const ranges = buffered(engine.video);
  for (let i = 0; i < ranges.length; i++) {
    if (local >= ranges.start(i) && local + 0.5 < ranges.end(i)) {
      const seekable = engine.video.seekable;
      for (let j = 0; j < seekable.length; j++) {
        if (local >= seekable.start(j) && local < seekable.end(j)) return true;
      }
    }
  }
  return false;
}
