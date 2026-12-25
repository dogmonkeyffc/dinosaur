import { useState } from 'react';
import { Button, Dialog, DialogTitle, DialogContent, DialogActions } from '@mui/material';
import { useResource } from '../lib/hooks';
import { ErrorMessage, Loading } from '../components/common';

type Finding = { library: string; file: string; issue: string };
export function LibraryHealth() {
  const [open, setOpen] = useState(false);
  const [limit, setLimit] = useState(50);
  const { data, error, loading } = useResource<Finding[]>(open ? '/api/admin/library-health' : null);
  return (
    <>
      <Button
        onClick={() => {
          setLimit(50);
          setOpen(true);
        }}
      >
        健康检查
      </Button>
      <Dialog open={open} onClose={() => setOpen(false)} fullWidth maxWidth="md">
        <DialogTitle>媒体库健康检查 {data?.length}</DialogTitle>
        <DialogContent>
          {loading && <Loading />}
          <ErrorMessage error={error} />
          {data?.length === 0 && '未发现异常'}
          {data?.slice(0, limit).map((f, i) => (
            <p key={i} style={{ overflowWrap: 'anywhere' }}>
              <strong>
                {f.library} · {f.issue}
              </strong>
              <br />
              {f.file}
            </p>
          ))}
          {data && data.length > limit && <Button onClick={() => setLimit(limit + 50)}>加载更多</Button>}
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setOpen(false)}>关闭</Button>
        </DialogActions>
      </Dialog>
    </>
  );
}
