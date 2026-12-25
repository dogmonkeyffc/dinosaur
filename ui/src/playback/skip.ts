import type { PlaybackEngine } from './engine';

export function autoSkip(engine: PlaybackEngine) {
  const { series_id, duration } = engine.info.item;
  if (!series_id) return () => {};
  let started = false;
  let ending = false;
  return () => {
    if (!engine.ready || engine.loading || engine.video.paused || !duration) return;
    const intro = Number(localStorage.getItem('intro:' + series_id));
    const outro = Number(localStorage.getItem('outro:' + series_id));
    if (intro + outro >= duration) return;
    const time = engine.position();
    if (!started) {
      started = true;
      if (time < intro) engine.seek(intro);
    }
    if (!ending && outro > 1 && time >= duration - outro && time < duration - 1) {
      ending = true;
      engine.seek(duration - 1);
    }
  };
}

export function skipFields(series: number) {
  const form = document.createElement('form');
  for (const [name, key] of [
    ['片头', 'intro:'],
    ['片尾', 'outro:'],
  ]) {
    const label = document.createElement('label');
    label.textContent = name + '（秒）';
    const input = document.createElement('input');
    input.type = 'number';
    input.min = '0';
    input.max = '3600';
    input.value = localStorage.getItem(key + series) || '0';
    input.onchange = () => {
      if (input.validity.valid) localStorage.setItem(key + series, input.value || '0');
    };
    input.style.cssText = 'width:70px;margin-right:10px;color:black;background:white';
    label.append(input);
    form.append(label);
  }
  form.onsubmit = (e) => e.preventDefault();
  return form;
}
