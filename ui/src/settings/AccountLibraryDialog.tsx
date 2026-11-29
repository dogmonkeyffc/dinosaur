import { Button, Checkbox, FormControlLabel, Stack } from '@mui/material';
import { useState } from 'react';
import { ErrorMessage, Loading, Modal } from '../components/common';
import { api } from '../lib/api';
import { useAction, useResource } from '../lib/hooks';

interface LibraryGrant {
  id: number;
  name: string;
  restricted: boolean;
  granted: boolean;
}

export function AccountLibraryDialog({ path, username, close, saved }: {
  path: string;
  username: string;
  close: () => void;
  saved: () => void;
}) {
  const resource = useResource<{ libraries: LibraryGrant[] }>(path);
  const action = useAction();
  const [decisions, setDecisions] = useState<Record<number, boolean>>({});
  const cancel = () => { if (!action.busy) close(); };
  const libraries = resource.data?.libraries ?? [];
  const changes = libraries
    .filter((library) => library.restricted && library.id in decisions && decisions[library.id] !== library.granted)
    .map((library) => ({ library_id: library.id, granted: decisions[library.id] }));

  return (
    <Modal title={`媒体库权限 · ${username}`} close={cancel}>
      <ErrorMessage error={resource.error} />
      {resource.error && <Button onClick={resource.reload}>重试</Button>}
      {resource.loading && <Loading />}
      {resource.data && (
        <form onSubmit={(event) => {
          event.preventDefault();
          if (!changes.length || resource.loading || resource.error) return;
          void action.run(async () => {
            await api(path, { method: 'PATCH', body: { changes } });
            saved();
          });
        }}>
          <Stack sx={{ maxHeight: '45vh', overflow: 'auto', px: 1 }}>
            {libraries.map((library) => library.restricted
              ? <FormControlLabel key={library.id} label={`${library.name} · 受限`}
                control={<Checkbox checked={decisions[library.id] ?? library.granted}
                  onChange={(_, checked) => setDecisions((current) => ({ ...current, [library.id]: checked }))} />}
                disabled={action.busy || resource.loading} />
              : <p key={library.id}>{library.name} · 公开</p>)}
            {!libraries.length && <p>暂无媒体库</p>}
          </Stack>
          <ErrorMessage error={action.error} />
          <div className="modal-actions">
            <Button onClick={cancel} disabled={action.busy}>取消</Button>
            <Button type="submit" variant="contained"
              disabled={action.busy || resource.loading || Boolean(resource.error) || !changes.length}>保存权限</Button>
          </div>
        </form>
      )}
    </Modal>
  );
}
