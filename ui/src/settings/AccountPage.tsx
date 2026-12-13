import { TerminalAccounts } from '../devices/TerminalAccounts';
import { FormInput } from '../components/FormInput';
import { Button, Card } from '@mui/material';
import type { FormEvent } from 'react';
import { useAuth } from '../auth/AuthProvider';
import { ErrorMessage, Heading } from '../components/common';
import { useToast } from '../components/Toast';
import { api } from '../lib/api';
import { useAction } from '../lib/hooks';
import { MobileLogin } from '../devices/MobileLogin';
import { TVLogin } from '../devices/TVLogin';
import { Devices } from '../devices/Devices';
import { AgentKeys } from './AgentKeys';
import { AccountManagement } from './AccountManagement';

export function AccountPage() {
  const auth = useAuth();
  const action = useAction();
  const notify = useToast();
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const values = new FormData(event.currentTarget);
    action.run(async () => {
      if (values.get('new_password') !== values.get('confirm_password'))
        throw new Error('两次输入的新密码不一致。');
      await api('/api/auth/password', {
        method: 'POST',
        body: { current_password: values.get('current_password'), new_password: values.get('new_password') },
      });
      auth.expired();
      notify('密码已更新，请重新登录。');
    });
  }
  return (
    <section id="account-section">
      <Heading title="账户安全" />
      {auth.user?.role === 'admin' && <AccountManagement currentID={auth.user.id} />}
      <MobileLogin />
      <TVLogin />
      <Devices />
      {auth.user?.role === 'admin' && <TerminalAccounts />}
      {auth.user?.role === 'admin' && <AgentKeys />}
      <Card className="account-card">
        <h2>修改密码</h2>
        <form id="password-form" onSubmit={submit}>
          <label>
            当前密码
            <FormInput
              className="form-control"
              name="current_password"
              type="password"
              autoComplete="current-password"
              required
              maxLength={1024}
            />
          </label>
          <label>
            新密码（至少 12 字节）
            <FormInput
              className="form-control"
              name="new_password"
              type="password"
              autoComplete="new-password"
              required
              maxLength={1024}
            />
          </label>
          <label>
            确认新密码
            <FormInput
              className="form-control"
              name="confirm_password"
              type="password"
              autoComplete="new-password"
              required
              maxLength={1024}
            />
          </label>
          <ErrorMessage error={action.error} />
          <Button variant="contained" disabled={action.busy} type="submit">
            更新密码
          </Button>
        </form>
      </Card>
    </section>
  );
}
