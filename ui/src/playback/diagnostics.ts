import type { PlaybackEngine } from './engine';

type Decoder = HTMLVideoElement & {
  webkitVideoDecodedByteCount?: number;
  webkitAudioDecodedByteCount?: number;
};
function bytes(video: Decoder) {
  if (video.webkitVideoDecodedByteCount == null) return;
  return video.webkitVideoDecodedByteCount + (video.webkitAudioDecodedByteCount || 0);
}

function explain(engine: PlaybackEngine) {
  const { plan } = engine.info;
  if (plan.mode === 'direct') return '原文件直放';
  if (plan.mode === 'remux') return '兼容封装 · 保留视频编码';
  if (plan.subtitle != null) return '转码 · 烧录字幕';
  if (engine.mode === 'compatible') return '转码 · 兼容模式';
  if (plan.quality && plan.quality !== 'auto' && plan.quality !== 'original') return '转码 · ' + plan.quality;
  return '转码 · 播放格式适配';
}

function toggle(engine: PlaybackEngine) {
  const previous = engine.root.querySelector('.playback-details');
  if (previous) {
    previous.remove();
    return;
  }
  const view = document.createElement('button');
  view.className = 'playback-details';
  view.style.cssText =
    'position:absolute;top:12%;left:3%;z-index:110;padding:14px;background:#101418dd;color:white;font:14px/1.7 monospace;white-space:pre-line;text-align:left;border:none;border-radius:10px;cursor:pointer';
  view.onclick = (event) => {
    event.stopPropagation();
    view.remove();
  };
  (engine.root.querySelector('.art-video-player') || engine.root).append(view);
  let last = bytes(engine.video);
  let then = performance.now();
  function update() {
    if (!view.isConnected || engine.disposed) return;
    const { video, info } = engine;
    const now = performance.now();
    const next = bytes(video);
    const rate =
      next != null && last != null && next > last && now - then > 500
        ? (((next - last) * 8) / (now - then) / 1000).toFixed(2) + ' Mbps'
        : '—';
    last = next;
    then = now;
    const position = engine.position();
    let buffer = 0;
    for (let i = 0; i < video.buffered.length; i++) {
      if (video.buffered.start(i) <= position && video.buffered.end(i) >= position)
        buffer = video.buffered.end(i) - position;
    }
    const frames = video.getVideoPlaybackQuality?.();
    view.textContent = [
      explain(engine),
      '源编码 ' + (info.item.video_codec || '—') + ' · ' + video.videoWidth + '×' + video.videoHeight,
      '解码码率 ' + rate,
      '缓冲 ' + buffer.toFixed(1) + ' 秒',
      '丢帧 ' + (frames?.droppedVideoFrames ?? '—') + ' / ' + (frames?.totalVideoFrames ?? '—'),
    ].join('\n');
    window.setTimeout(update, 1000);
  }
  update();
}
export function diagnosticControl(engine: PlaybackEngine) {
  return { name: 'diagnostics', position: 'right', index: 99, html: '诊断', click: () => toggle(engine) };
}
