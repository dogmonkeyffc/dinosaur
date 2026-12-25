import { LibraryHealth } from './LibraryHealth';
import { FormInput } from '../components/FormInput';
import { Button, Card, ToggleButton, ToggleButtonGroup } from '@mui/material';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../auth/AuthProvider';
import { ErrorMessage, Heading, Icon, Loading } from '../components/common';
import { useAction } from '../lib/hooks';
import { activeJob, scanDescription } from '../lib/format';
import type { Library } from '../lib/types';
import { useLibraries } from './LibraryProvider';
import { DeleteLibrary, LibraryDialog } from './LibraryDialog';
import { LibraryAccessDialog } from './LibraryAccessDialog';
import { LibraryCardMenu } from './LibraryCardMenu';
import { libraryPath } from '../layout/navigation';

export function LibrariesPage() {
  const { user } = useAuth();
  const { libraries, loading, error, scan, reload } = useLibraries();
  const admin = user?.role === 'admin';
  const action = useAction();
  const [filter, setFilter] = useState('all');
  const [query, setQuery] = useState('');
  const [editing, setEditing] = useState<Library | null | undefined>();
  const [deleting, setDeleting] = useState<Library>();
  const [access, setAccess] = useState<Library>();
  const items = libraries.filter(
    (item) =>
      (filter === 'all' || item.type === filter) &&
      item.name.toLocaleLowerCase().includes(query.trim().toLocaleLowerCase()),
  );
  return (
    <section id="libraries-section">
      <Heading title="媒体库">
        {admin && <LibraryHealth />}
        {admin && (
          <Button
            variant="contained"

            onClick={() => setEditing(null)}
          >
            <Icon name="plus" />
            添加媒体库
          </Button>
        )}
      </Heading>
      <div className="list-toolbar">
        <ToggleButtonGroup
          value={filter}
          exclusive
          size="small"
          aria-label="媒体类型"
          onChange={(_, value) => {
            if (value) setFilter(value);
          }}
        >
          <ToggleButton value="all">全部 {libraries.length}</ToggleButton>
          <ToggleButton value="movie">电影</ToggleButton>
          <ToggleButton value="tv">电视剧</ToggleButton>
          <ToggleButton value="video">普通视频</ToggleButton>
        </ToggleButtonGroup>
        <label className="search-field">
          <FormInput
            className="form-control"
            type="search"
            startAdornment={<Icon name="search" />}
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder="搜索媒体库"
            aria-label="搜索媒体库"
          />
        </label>
      </div>
      <ErrorMessage error={error || action.error} />
      {error && (
        <Button variant="text" className="text-button" onClick={reload}>
          重新读取
        </Button>
      )}
      {loading && !libraries.length && <Loading />}
      <div className="library-grid" aria-live="polite">
        {items.map((item) => {
          const scanning = activeJob(item.scan?.status);
          return (
            <Card key={item.id} className="library-card">
              <div className="card-top">
                <span className={`library-type-icon ${item.type === 'tv' ? 'tv' : ''}`}>
                  <Icon name={item.type === 'tv' ? 'tv' : 'film'} />
                </span>
                <div className="card-actions">
                  <span className="type-tag">
                    {item.type === 'tv' ? '电视剧' : item.type === 'video' ? '普通视频' : '电影'}
                  </span>
                  {admin && (
                    <LibraryCardMenu
                      name={item.name}
                      scanning={scanning}
                      grant={() => setAccess(item)}
                      edit={() => setEditing(item)}
                      remove={() => setDeleting(item)}
                    />
                  )}
                </div>
              </div>
              <h2>{item.name}</h2>
              {item.root_path && (
                <p className="card-path" title={item.root_path}>
                  {item.root_path}
                </p>
              )}
              <div className="card-bottom">
                <span className={`card-status ${admin && !item.available ? 'unavailable' : ''}`}>
                  <span className="status-dot" />
                  {admin ? (item.available ? '目录可访问' : '目录暂不可用') : '已配置'}
                </span>
              </div>
              <div className="library-browse-row">
                <Link className="text-button" to={libraryPath(item)}>
                  {item.type === 'tv' ? '查看剧集' : item.type === 'video' ? '查看视频' : '查看电影'}{' '}
                  <span>{item.media_count || 0}</span>
                </Link>
                {admin && (
                  <Button
                    variant="text"
                    className="text-button"
                    disabled={scanning || action.busy}
                    onClick={() => action.run(() => scan([item]))}
                  >
                    {scanning ? '正在扫描…' : '重新扫描'}
                  </Button>
                )}
              </div>
              {admin && item.scan && <p className="scan-summary">{scanDescription(item.scan)}</p>}
            </Card>
          );
        })}
      </div>
      {!loading && !items.length && (
        <div className="empty-state">
          <h2>{libraries.length ? '没有找到匹配的媒体库' : '暂无媒体库'}</h2>
          {admin && !libraries.length && (
            <Button variant="outlined" onClick={() => setEditing(null)}>
              添加媒体库
            </Button>
          )}
        </div>
      )}
      {editing !== undefined && (
        <LibraryDialog item={editing || undefined} close={() => setEditing(undefined)} />
      )}
      {access && <LibraryAccessDialog item={access} close={() => setAccess(undefined)} />}
      {deleting && <DeleteLibrary item={deleting} close={() => setDeleting(undefined)} />}
    </section>
  );
}
