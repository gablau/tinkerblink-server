import { useState, type FormEvent } from 'react';
import { api, assignments, type AssignmentInfo } from '../api';
import { Badge, Message, PageHeader, Status, When } from '../components';
import { displayName } from '../format';
import { errorMessage, href, useApiCall, useLoad } from '../hooks';

export const MIN_PASSWORD = 8;

export function UsersPage() {
  const users = useLoad(api.users, []);
  const linked = useLoad(assignments.list, []);
  const [creating, setCreating] = useState(false);
  const [created, setCreated] = useState<string>();

  return (
    <>
      <PageHeader title="Users">
        <button type="button" onClick={() => { users.reload(); linked.reload(); }}>Refresh</button>
        <button type="button" className="primary" onClick={() => setCreating(true)} disabled={creating}>
          New user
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
          User {created} created: they can log in from the app right away with the chosen password.
        </Message>
      )}

      <Status loading={users.loading && !users.data} error={users.error} onRetry={users.reload} />
      {users.data && (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Email</th>
                <th>Name</th>
                <th className="num">Projects</th>
                <th>Assigned projects</th>
                <th className="num">Devices online</th>
                <th className="num">Apps connected</th>
                <th>Last login</th>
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
                  <td className="num">
                    {u.projects}
                    <SharedWithOthers owner={u.email} all={linked.data} />
                  </td>
                  <td><AssignedProjects viewer={u.email} all={linked.data} /></td>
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
      setError('The two passwords do not match.');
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
      <h2>New user</h2>
      <div className="grid">
        <label>
          Email
          <input type="email" required value={email} onChange={(e) => setEmail(e.target.value)} autoFocus />
        </label>
        <label>
          Name (optional)
          <input value={name} onChange={(e) => setName(e.target.value)} />
        </label>
        <label>
          Password
          <input type="password" autoComplete="new-password" required minLength={MIN_PASSWORD}
                 value={password} onChange={(e) => setPassword(e.target.value)} />
        </label>
        <label>
          Repeat password
          <input type="password" autoComplete="new-password" required minLength={MIN_PASSWORD}
                 value={repeat} onChange={(e) => setRepeat(e.target.value)} />
        </label>
      </div>
      <label className="check">
        <input type="checkbox" checked={isSuperAdmin} onChange={(e) => setSuperAdmin(e.target.checked)} />
        Administrator (can open this panel)
      </label>
      <p className="muted">At least {MIN_PASSWORD} characters. The user logs in to the app with email and password.</p>
      {error && <Message kind="error">{error}</Message>}
      <div className="actions">
        <button type="button" onClick={onCancel} disabled={busy}>Cancel</button>
        <button type="submit" className="primary" disabled={busy}>{busy ? 'Creating…' : 'Create user'}</button>
      </div>
    </form>
  );
}

// projects of other users the user sees in his app
function AssignedProjects({ viewer, all }: { viewer: string; all?: AssignmentInfo[] }) {
  const mine = (all ?? []).filter((a) => a.viewer === viewer);
  if (mine.length === 0) {
    return null;
  }
  return (
    <div className="chips">
      {mine.map((a) => (
        <span key={`${a.owner}/${a.dashId}`} className={a.active ? "chip" : "chip inactive"}
              title={`owned by ${a.owner} · ${a.control ? "control" : "view only"}`
                + (a.active ? "" : " · not visible: project deleted or conflicting id")}>
          {a.projectName || `Project ${a.dashId}`}
          {!a.control && <span className="chip-mark"> · view only</span>}
        </span>
      ))}
    </div>
  );
}

// how many projects of the owner are assigned to other users
function SharedWithOthers({ owner, all }: { owner: string; all?: AssignmentInfo[] }) {
  const projects = new Set((all ?? []).filter((a) => a.owner === owner).map((a) => a.dashId));
  return projects.size === 0 ? null : <div className="muted small">{projects.size} assigned to others</div>;
}
