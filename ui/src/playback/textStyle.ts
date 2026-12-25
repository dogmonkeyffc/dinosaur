import type { PlaybackInfo } from '../lib/types';
import type { PlaybackEngine } from './engine';
import { applySubtitle } from './subtitles';

export const pref = (key: string, fallback: string) => localStorage.getItem('text:' + key) || fallback;
export function preferred(info: PlaybackInfo) {
  const fallback = info.selected_subtitle == null ? '' : String(info.selected_subtitle);
  const languages = pref('lang', 'auto').split('|');
  if (languages[0] === 'auto' || info.plan.subtitle != null) return fallback;
  const track = info.subtitles.find(
    (t) => t.delivery === 'text' && languages.includes(t.language?.toLowerCase().split('-')[0] || ''),
  );
  return track ? String(track.id) : fallback;
}
export function editStyle(engine: PlaybackEngine) {
  const box = document.createElement('dialog');
  box.style.cssText = 'background:#202328;border:0;border-radius:14px;color:white;padding:24px';
  const fields: Record<string, HTMLSelectElement> = {};
  function add(key: string, title: string, choices: string[], values = choices) {
    const label = document.createElement('label');
    label.style.cssText = 'display:flex;justify-content:space-between;gap:24px;margin-bottom:16px';
    label.textContent = title;
    const select = document.createElement('select');
    select.style.cssText = 'color:black;background:white;min-width:110px';
    choices.forEach((name, i) => select.add(new Option(name, values[i])));
    select.value = pref(key, values[0]);
    fields[key] = select;
    label.append(select);
    box.append(label);
  }
  add('size', '字号', ['100%', '75%', '125%', '150%', '200%'], ['1', '0.75', '1.25', '1.5', '2']);
  add('line', '距底部（行）', ['3', '1', '2', '4', '5']);
  add('color', '颜色', ['白色', '黄色', '青色'], ['white', 'yellow', 'cyan']);
  add('delay', '延迟（秒）', ['0', '-2', '-1', '-0.5', '-0.25', '0.25', '0.5', '1', '2']);
  add(
    'lang',
    '语言',
    ['自动选择', '中文', '英语', '日语', '韩语'],
    ['auto', 'zh|chi|zho|chs|cht', 'en|eng', 'ja|jpn', 'ko|kor'],
  );
  const save = document.createElement('button');
  save.textContent = '保存';
  save.style.cssText = 'background:#d9efd9;color:black;padding:8px 24px;border-radius:8px';
  save.onclick = () => {
    Object.entries(fields).forEach(([key, select]) => localStorage.setItem('text:' + key, select.value));
    box.close();
    applySubtitle(engine);
  };
  box.append(save);
  box.onclose = () => box.remove();
  box.onkeydown = (e) => e.stopPropagation();
  box.onclick = (e) => e.stopPropagation();
  engine.root.append(box);
  box.showModal();
}
