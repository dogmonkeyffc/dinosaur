import { Button } from '@mui/material';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../lib/api';
import { message } from '../lib/errors';
import { useResource } from '../lib/hooks';
import { ErrorMessage } from '../components/common';
import { Poster } from './MediaCard';

export function SaveButton({
  kind,
  id,
  list = 'favorites',
  label = '收藏',
}: {
  kind: string;
  id: number;
  list?: string;
  label?: string;
}) {
  const path = `/api/me/${list}/${kind}/${id}`;
  const state = useResource<{ enabled: boolean }>(path);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  async function change() {
    setBusy(true);
    setError('');
    try {
      await api(path, { method: 'PUT', body: { enabled: !state.data?.enabled } });
      state.reload();
    } catch (e) {
      setError(message(e));
    } finally {
      setBusy(false);
    }
  }
  return (
    <>
      <Button
        variant={state.data?.enabled ? 'contained' : 'outlined'}
        disabled={busy || state.loading}
        onClick={state.error ? state.reload : change}
      >
        {state.data?.enabled ? '已' : ''}
        {label}
      </Button>
      <ErrorMessage error={error || state.error} />
    </>
  );
}

type Entry = {
  unseen?: number;
  fresh?: number;
  resume?: { season_number: number; episode_number: number };
  id: number;
  type: string;
  title: string;
  poster_url: string;
};
export function SavedShelf({ list = 'favorites', title = '我的收藏' }: { list?: string; title?: string }) {
  const { data, error } = useResource<{ items: Entry[] }>(`/api/me/${list}`);
  const [all, setAll] = useState(false);
  if (error) return <ErrorMessage error={error} />;
  if (!data?.items.length) return null;
  return (
    <section className="home-shelf">
      <div className="shelf-heading">
        <h2>{title}</h2>
        {data.items.length > 6 && <Button onClick={() => setAll(!all)}>{all ? '收起' : '查看全部'}</Button>}
      </div>
      <div className="movie-grid">
        {data.items.slice(0, all ? undefined : 6).map((item) => (
          <Link
            key={item.type + item.id}
            to={`/${item.type === 'tv' ? 'series' : 'movies'}/${item.id}`}
            style={{ color: 'inherit', textDecoration: 'none' }}
          >
            <Poster title={item.title} url={item.poster_url} className="movie-poster" />
            <strong>{item.title}</strong>
            {list === 'following' && (
              <div>
                {item.resume
                  ? `第 ${item.resume.season_number} 季第 ${item.resume.episode_number} 集 · 未看 ${item.unseen} 集`
                  : '已看完'}
                {item.fresh ? ` · 新增 ${item.fresh} 集` : ''}
              </div>
            )}
          </Link>
        ))}
      </div>
    </section>
  );
}
