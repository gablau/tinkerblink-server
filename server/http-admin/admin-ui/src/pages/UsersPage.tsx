import { useState, type FormEvent } from 'react';
import { api } from '../api';
import { Badge, Message, PageHeader, Status, When } from '../components';
import { displayName } from '../format';
import { errorMessage, href, useApiCall, useLoad } from '../hooks';

export const MIN_PASSWORD = 8;

export function UsersPage() {
  const users = useLoad(api.users, []);
  const [creating, setCreating] = useState(false);
  const [created, setCreated] = useState<string>();

  return (
    <>
      <PageHeader title="Utenti">
        <button type="button" onClick={users.reload}>Aggiorna</button>
        <button type="button" className="primary" onClick={() => setCreating(true)} disabled={creating}>
          Nuovo utente
        </button>
      </PageHeader>

      {creating && (
        <CreateUserForm
          onCancel={() => setCreating(false)}
          onCreated={(email) => {
            setCreating(false);
            setCreated(email);
            users.reload();
          }}
        />
      )}
      {created && (
        <Message kind="ok">
          Utente {created} creato: può accedere subito dall'app con la password scelta.
        </Message>
      )}

      <Status loading={users.loading && !users.data} error={users.error} onRetry={users.reload} />
      {users.data && (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Email</th>
                <th>Nome</th>
                <th className="num">Progetti</th>
                <th className="num">Device online</th>
                <th className="num">App collegate</th>
                <th>Ultimo accesso</th>
              </tr>
            </thead>
            <tbody>
              {users.data.map((u) => (
                <tr key={u.email}>
                  <td>
                    <a href={href({ page: 'user', email: u.email })}>{u.email}</a>{' '}
                    {u.isSuperAdmin && <Badge kind="admin">admin</Badge>}
                  </td>
                  <td>{displayName(u)}</td>
                  <td className="num">{u.projects}</td>
                  <td className="num">
                    {u.devicesOnline} / {u.devices}
                  </td>
                  <td className="num">{u.appsConnected}</td>
                  <td>
                    <When ts={u.lastLoggedAt} />
                    {u.lastLoggedIP && <span className="muted"> · {u.lastLoggedIP}</span>}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  );
}

function CreateUserForm({ onCancel, onCreated }: { onCancel: () => void; onCreated: (email: string) => void }) {
  const run = useApiCall();
  const [email, setEmail] = useState('');
  const [name, setName] = useState('');
  const [password, setPassword] = useState('');
  const [repeat, setRepeat] = useState('');
  const [isSuperAdmin, setSuperAdmin] = useState(false);
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (password !== repeat) {
      setError('Le due password non coincidono.');
      return;
    }
    setBusy(true);
    setError(undefined);
    try {
      const user = await run(() => api.createUser({ email, password, name, isSuperAdmin }));
      onCreated(user.email);
    } catch (e) {
      setError(errorMessage(e));
      setBusy(false);
    }
  }

  return (
    <form className="card form" onSubmit={submit}>
      <h2>Nuovo utente</h2>
      <div className="grid">
        <label>
          Email
          <input type="email" required value={email} onChange={(e) => setEmail(e.target.value)} autoFocus />
        </label>
        <label>
          Nome (facoltativo)
          <input value={name} onChange={(e) => setName(e.target.value)} />
        </label>
        <label>
          Password
          <input type="password" autoComplete="new-password" required minLength={MIN_PASSWORD}
                 value={password} onChange={(e) => setPassword(e.target.value)} />
        </label>
        <label>
          Ripeti la password
          <input type="password" autoComplete="new-password" required minLength={MIN_PASSWORD}
                 value={repeat} onChange={(e) => setRepeat(e.target.value)} />
        </label>
      </div>
      <label className="check">
        <input type="checkbox" checked={isSuperAdmin} onChange={(e) => setSuperAdmin(e.target.checked)} />
        Amministratore (può entrare in questo pannello)
      </label>
      <p className="muted">Almeno {MIN_PASSWORD} caratteri. L'utente userà email e password nell'app.</p>
      {error && <Message kind="error">{error}</Message>}
      <div className="actions">
        <button type="button" onClick={onCancel} disabled={busy}>Annulla</button>
        <button type="submit" className="primary" disabled={busy}>{busy ? 'Creazione…' : 'Crea utente'}</button>
      </div>
    </form>
  );
}
