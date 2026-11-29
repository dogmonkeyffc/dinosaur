import { Button } from '@mui/material';
import { ErrorMessage, Modal } from '../components/common';
import { FormInput } from '../components/FormInput';
import { api } from '../lib/api';
import { useAction } from '../lib/hooks';

export function AccountPasswordDialog({ path, username, close, saved }: {
  path: string;
  username: string;
  close: () => void;
  saved: () => void;
}) {
  const action = useAction();
  const cancel = () => { if (!action.busy) close(); };

  return (
    <Modal title={`重置密码 · ${username}`} close={cancel}>
      <form onSubmit={(event) => {
        event.preventDefault();
        const values = new FormData(event.currentTarget);
        const password = String(values.get('password'));
        void action.run(async () => {
          const length = new TextEncoder().encode(password).length;
          if (length < 12 || length > 1024) throw new Error('密码须为 12 至 1024 字节。');
          if (password !== values.get('confirmation')) throw new Error('两次输入的密码不一致。');
          await api(path, { method: 'PUT', body: { new_password: password } });
          saved();
        });
      }}>
        <label>新密码<FormInput name="password" type="password" autoComplete="new-password" required disabled={action.busy} /></label>
        <label>再次输入新密码<FormInput name="confirmation" type="password" autoComplete="new-password" required disabled={action.busy} /></label>
        <p>重置后，该账号已登录的设备需要重新登录。</p>
        <ErrorMessage error={action.error} />
        <div className="modal-actions">
          <Button onClick={cancel} disabled={action.busy}>取消</Button>
          <Button type="submit" variant="contained" disabled={action.busy}>确认重置</Button>
        </div>
      </form>
    </Modal>
  );
}
