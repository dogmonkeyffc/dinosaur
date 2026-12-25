import { Button } from '@mui/material';
import { useCallback, useMemo, useEffect, useRef, useState } from 'react';
import { useLocation, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { ErrorMessage, Icon, Loading } from '../components/common';
import { useToast } from '../components/Toast';
import { useResource } from '../lib/hooks';
import { message } from '../lib/errors';
import type { PlaybackInfo } from '../lib/types';
import { PlaybackEngine } from './engine';
import { browserHEVC } from './capabilities';
import { useActiveLibrary } from '../layout/useActiveLibrary';

export function PlayerPage() {
  const { id } = useParams();
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const { from, backState, videoQueue } = useLocation().state || {};
  const notify = useToast();
  const root = useRef<HTMLDivElement>(null);
  const engine = useRef<PlaybackEngine | null>(null);
  const [status, setStatus] = useState('正在准备…');
  const [error, setError] = useState('');
  const query = new URLSearchParams({ subtitle: 'auto', hevc: browserHEVC() });
  if (!videoQueue) {
    query.set('queue', '1');
    const search = new URLSearchParams(backState?.from?.split('?')[1]).get('q');
    if (search) query.set('q', search);
  }
  const resource = useResource<PlaybackInfo>(`/api/playback/${id}?${query}`);
  const queue: number[] | undefined = videoQueue ?? resource.data?.video_queue;
  const info = useMemo(() => {
    const data = resource.data;
    if (data?.item.id !== Number(id)) return undefined;
    if (data.item.type !== 'video' || !queue || queue[0] !== data.item.id || queue.length < 2) return data;
    return { ...data, next_episode: { id: queue[1], title: '' } };
  }, [id, resource.data, queue]);
  useActiveLibrary(info?.item.library_id);
  const beginning = params.get('beginning') === '1';
  const goBack = useCallback(() => {
    const path = info?.item.series_id
      ? `/series/${info.item.series_id}`
      : info
        ? `/movies?library_id=${info.item.library_id}`
        : '/';
    navigate(from || path, { replace: true, state: backState });
  }, [backState, from, info, navigate]);
  useEffect(() => {
    if (!info || !root.current) return;
    document.title = `${info.item.series_id ? info.item.series_title + ' · ' : ''}${info.item.title} · Dinosaur`;
    setError('');
    try {
      const instance = new PlaybackEngine(
        root.current,
        info,
        {
          status: setStatus,
          error: setError,
          notify,
          back: goBack,
          next: (next) =>
            navigate(`/watch/${next}?beginning=1`, {
              replace: true,
              state: {
                kind: info.item.type === 'video' ? 'video' : 'tv',
                from,
                backState,
                videoQueue: queue?.slice(1),
              },
            }),
        },
        beginning,
      );
      engine.current = instance;
      return () => {
        instance.destroy();
        engine.current = null;
      };
    } catch (reason) {
      setError(message(reason));
    }
  }, [info, queue, beginning, backState, from, goBack, navigate, notify]);
  return (
    <section id="player-section" className="player-page" aria-label="媒体播放器">
      <div className="player-stage">
        <div ref={root} id="player-art" className="artplayer-host" />
      </div>
      {(!info || (error && !engine.current)) && (
        <div className="player-fallback-nav">
          <Button startIcon={<Icon name="arrow" />} onClick={goBack}>
            退出播放
          </Button>
        </div>
      )}
      {resource.loading && !info && (
        <div className="player-loading">
          <Loading />
        </div>
      )}
      <span className="player-accessible" role="status">
        {status}
      </span>
      {(error || resource.error) && (
        <div className="player-error-overlay">
          <ErrorMessage error={error || resource.error} />
          <Button
            variant="text"
            className="text-button"
            onClick={() =>
              engine.current ? engine.current.changeSource({ mode: 'compatible' }) : resource.reload()
            }
          >
            {engine.current ? '重试兼容模式' : '重新载入'}
          </Button>
        </div>
      )}
    </section>
  );
}
