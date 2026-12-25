import { Link } from 'react-router-dom';
import { SavedShelf } from './Saved';
import { Button, LinearProgress, Paper } from '@mui/material';
import { useEffect } from 'react';
import { useAuth } from '../auth/AuthProvider';
import { ButtonLink } from '../components/ButtonLink';
import { ErrorMessage, Heading, Icon, Loading } from '../components/common';
import { clock } from '../lib/format';
import { useResource } from '../lib/hooks';
import type { Movie, Page, Series } from '../lib/types';
import { useLibraries } from '../libraries/LibraryProvider';
import { MediaCard, Poster } from './MediaCard';

function Shelf({ title, path, items }: { title: string; path: string; items: (Movie | Series)[] }) {
  if (!items.length) return null;
  return (
    <section className="home-shelf" aria-label={title}>
      <div className="shelf-heading">
        <h2>{title}</h2>
        <ButtonLink to={path}>查看全部{title}</ButtonLink>
      </div>
      <div className="movie-grid">
        {items.map((item) => (
          <MediaCard key={item.id} item={item} />
        ))}
      </div>
    </section>
  );
}

type Recent = Movie & { series_poster_url?: string; episode_number?: number };
function displayTitle(item: Recent) {
  return item.series_title
    ? `${item.series_title} · 第 ${item.season_number} 季第 ${item.episode_number} 集`
    : item.title;
}

export function HomePage() {
  const { user } = useAuth();
  const libraries = useLibraries();
  const recent = useResource<{ items: Recent[] }>('/api/playback/continue?type=all');
  const movies = useResource<Page<Movie>>('/api/media?page_size=6');
  const series = useResource<Page<Series>>('/api/series?page_size=6');
  const videos = useResource<Page<Movie>>('/api/media?type=video&page_size=6');
  const scanSignature = libraries.libraries
    .map((item) => `${item.id}:${item.media_count}:${item.scan?.status}`)
    .join(',');
  useEffect(() => {
    recent.reload();
    movies.reload();
    series.reload();
    videos.reload();
  }, [scanSignature, recent.reload, movies.reload, series.reload, videos.reload]);
  const [featured, ...others] = recent.data?.items || [];
  const loading = movies.loading || series.loading || videos.loading || libraries.loading;
  const error = recent.error || movies.error || series.error || videos.error || libraries.error;
  const hasMedia = Boolean(movies.data?.total || series.data?.total || videos.data?.total);
  return (
    <section className="home-page">
      <Heading title="看片室" />
      <ErrorMessage error={error} />
      {error && (
        <Button
          onClick={() => {
            recent.reload();
            movies.reload();
            series.reload();
            libraries.reload();
          }}
        >
          重试读取
        </Button>
      )}
      {loading && !hasMedia && <Loading />}
      {featured && (
        <Paper component="section" className="resume-reel" aria-label="继续观看">
          <div className="resume-copy">
            <h2>{displayTitle(featured)}</h2>
            <p>
              {featured.position ? '已观看 ' + clock(featured.position) : '下一集'}
              {featured.duration > 0 ? ` / ${clock(featured.duration)}` : ''}
            </p>
            {featured.duration > 0 && (
              <LinearProgress
                variant="determinate"
                value={Math.min(100, (100 * featured.position) / featured.duration)}
                aria-label="观看进度"
              />
            )}
            <ButtonLink
              to={`/watch/${featured.id}`}
              state={{ kind: featured.series_id ? 'tv' : featured.type, from: '/' }}
              variant="contained"
            >
              继续播放
            </ButtonLink>
          </div>
          <Poster
            url={featured.series_poster_url || featured.poster_url}
            title={displayTitle(featured)}
            className="resume-poster"
          />
        </Paper>
      )}
      {others.length > 0 && (
        <section className="home-shelf">
          <h2>继续观看</h2>
          <div className="movie-grid">
            {others.slice(0, 6).map((item) => (
              <Link
                key={item.id}
                to={`/watch/${item.id}`}
                state={{ kind: item.series_id ? 'tv' : item.type, from: '/' }}
                style={{ color: 'inherit', textDecoration: 'none' }}
              >
                <Poster
                  url={item.series_poster_url || item.poster_url}
                  title={displayTitle(item)}
                  className="movie-poster"
                />
                <strong>{displayTitle(item)}</strong>
                <div>{item.position ? clock(item.position) : '下一集'}</div>
              </Link>
            ))}
          </div>
        </section>
      )}
      <SavedShelf list="following" title="追剧中心" />
      <SavedShelf />
      <SavedShelf list="recommendations" title="猜你喜欢" />
      <Shelf title="电影" path="/movies" items={movies.data?.items || []} />
      <Shelf title="剧集" path="/series" items={series.data?.items || []} />
      <Shelf title="普通视频" path="/videos" items={videos.data?.items || []} />
      {!loading && !hasMedia && !error && (
        <div className="empty-state">
          <Icon name="film" />
          <h2>片架还是空的</h2>
          {user?.role === 'admin' && (
            <ButtonLink to="/settings" variant="contained">
              打开媒体库设置
            </ButtonLink>
          )}
        </div>
      )}
    </section>
  );
}
