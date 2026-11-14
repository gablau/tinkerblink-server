import { useState, type FormEvent } from 'react';
import {
  api,
  assignments,
  shareLinks,
  type AssignmentInfo,
  type DeviceInfo,
  type ProjectInfo,
  type ShareLinkInfo,
  type UserSummary,
} from '../api';
import { Badge, Message, OnlineBadge, PageHeader, Status, When } from '../components';
import { displayName, formatConnection, formatDate } from '../format';
import { errorMessage, href, useApiCall, useLoad } from '../hooks';
import { AssignedToUser, ProjectViewers } from './Assignments';
import { ProjectShareLinks } from './ShareLinks';
import { MIN_PASSWORD } from './UsersPage';

export function UserPage({ email, adminEmail }: { email: string; adminEmail: string }) {
  const users = useLoad(api.users, []);
  const projects = useLoad(() => api.projects(email), [email]);
  const assigned = useLoad(assignments.list, []);
  const links = useLoad(shareLinks.list, []);
  const user = users.data?.find((u) => u.email === email);
  const isSelf = email === adminEmail;

  if (users.data && !user) {
    return (
      <>
        <PageHeader title={email} />
        <Message kind="error">User not found.</Message>
        <p><a href={href({ page: 'users' })}>Back to users</a></p>
      </>
    );
  }

  return (
    <>
      <p className="breadcrumb"><a href={href({ page: 'users' })}>Users</a> ›</p>
      <PageHeader title={email}>
        <button type="button" onClick={() => { users.reload(); projects.reload(); assigned.reload(); links.reload(); }}>
          Refresh
        </button>
      </PageHeader>
      <Status loading={users.loading && !users.data} error={users.error} onRetry={users.reload} />

      {user && (
        <>
          <section className="card">
            <dl className="facts">
              <dt>Name</dt>
              <dd>{displayName(user) || '—'}</dd>
              <dt>Role</dt>
              <dd>{user.isSuperAdmin ? <Badge kind="admin">administrator</Badge> : 'user'}</dd>
              <dt>Last login from the app</dt>
              <dd>
                <When ts={user.lastLoggedAt} />
                {user.lastLoggedIP && <span className="muted"> · {user.lastLoggedIP}</span>}
              </dd>
              <dt>Apps connected now</dt>
              <dd>{user.appsConnected}</dd>
              <dt>Profile last modified</dt>
              <dd>{formatDate(user.lastModifiedTs)}</dd>
            </dl>
          </section>

          <div className="columns">
            <PasswordForm email={email} />
            <section className="card">
              <h2>Role and deletion</h2>
              <SuperAdminToggle user={user} isSelf={isSelf} onChanged={users.reload} />
              <DeleteUser email={email} isSelf={isSelf} />
            </section>
          </div>

          {assigned.data && users.data && (
            <AssignedToUser email={email} all={assigned.data} users={users.data} onChanged={assigned.reload} />
          )}
        </>
      )}

      <h2>Projects</h2>
      <Status loading={projects.loading && !projects.data} error={projects.error} onRetry={projects.reload} />
      {projects.data?.length === 0 && <p className="muted">No projects.</p>}
      {projects.data?.map((p) => (
        <Project key={p.id} email={email} project={p} assigned={assigned.data ?? []} links={links.data ?? []}
                 onChanged={() => { projects.reload(); assigned.reload(); links.reload(); }} />
      ))}
    </>
  );
}

function PasswordForm({ email }: { email: string }) {
  const run = useApiCall();
  const [password, setPassword] = useState('');
  const [repeat, setRepeat] = useState('');
  const [result, setResult] = useState<{ kind: 'ok' | 'error'; text: string }>();
  const [busy, setBusy] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (password !== repeat) {
      setResult({ kind: 'error', text: 'The two passwords do not match.' });
      return;
    }
    setBusy(true);
    try {
      await run(() => api.changePassword(email, password));
      setPassword('');
      setRepeat('');
      setResult({ kind: 'ok', text: 'Password changed. Connected apps must log in again.' });
    } catch (e) {
      setResult({ kind: 'error', text: errorMessage(e) });
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className="card form" onSubmit={submit}>
      <h2>Change password</h2>
      <label>
        New password
        <input type="password" autoComplete="new-password" required minLength={MIN_PASSWORD}
               value={password} onChange={(e) => setPassword(e.target.value)} />
      </label>
      <label>
        Repeat password
        <input type="password" autoComplete="new-password" required minLength={MIN_PASSWORD}
               value={repeat} onChange={(e) => setRepeat(e.target.value)} />
      </label>
      <p className="muted">The user's apps are disconnected; shared access stays.</p>
      {result && <Message kind={result.kind}>{result.text}</Message>}
      <div className="actions">
        <button type="submit" className="primary" disabled={busy}>Change password</button>
      </div>
    </form>
  );
}

function SuperAdminToggle({ user, isSelf, onChanged }: { user: UserSummary; isSelf: boolean; onChanged: () => void }) {
  const run = useApiCall();
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);

  async function toggle() {
    setBusy(true);
    setError(undefined);
    try {
      await run(() => api.setSuperAdmin(user.email, !user.isSuperAdmin));
      onChanged();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="row">
      <p>
        {user.isSuperAdmin
          ? 'Can open this panel and manage all users.'
          : 'Regular user: cannot open this panel.'}
      </p>
      <button type="button" onClick={toggle} disabled={busy || (isSelf && user.isSuperAdmin)}
              title={isSelf ? 'You cannot remove your own administrator rights' : undefined}>
        {user.isSuperAdmin ? 'Remove administrator rights' : 'Make administrator'}
      </button>
      {error && <Message kind="error">{error}</Message>}
    </div>
  );
}

function DeleteUser({ email, isSelf }: { email: string; isSelf: boolean }) {
  const run = useApiCall();
  const [confirm, setConfirm] = useState('');
  const [open, setOpen] = useState(false);
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);

  if (isSelf) {
    return <p className="muted">You cannot delete your own user.</p>;
  }

  async function remove(event: FormEvent) {
    event.preventDefault();
    setBusy(true);
    try {
      await run(() => api.deleteUser(email));
      window.location.hash = href({ page: 'users' });
    } catch (e) {
      setError(errorMessage(e));
      setBusy(false);
    }
  }

  if (!open) {
    return (
      <div className="row">
        <button type="button" className="danger" onClick={() => setOpen(true)}>Delete user…</button>
      </div>
    );
  }
  return (
    <form className="danger-zone" onSubmit={remove}>
      <p>
        All connections are closed, the tokens of the devices and of the share links stop working and
        the data history is deleted. The profile file is moved to the <code>deleted</code> folder.
      </p>
      <label>
        Type the email to confirm
        <input value={confirm} onChange={(e) => setConfirm(e.target.value)} autoFocus />
      </label>
      {error && <Message kind="error">{error}</Message>}
      <div className="actions">
        <button type="button" onClick={() => setOpen(false)} disabled={busy}>Cancel</button>
        <button type="submit" className="danger" disabled={busy || confirm.trim().toLowerCase() !== email}>
          Delete permanently
        </button>
      </div>
    </form>
  );
}

function Project({ email, project, assigned, links, onChanged }: {
  email: string;
  project: ProjectInfo;
  assigned: AssignmentInfo[];
  links: ShareLinkInfo[];
  onChanged: () => void;
}) {
  return (
    <section className="card">
      <div className="project-title">
        <h3>{project.name || `Project ${project.id}`}</h3>
        <span className="muted">
          id {project.id} · {project.widgets} widgets · updated {formatDate(project.updatedAt)}
        </span>
        {project.isShared && <Badge kind="info">shared</Badge>}
      </div>
      <ProjectViewers owner={email} project={project} all={assigned} onChanged={onChanged} />
      <ProjectShareLinks owner={email} project={project} all={links} onChanged={onChanged} />
      {project.devices.length === 0 ? (
        <p className="muted">No devices.</p>
      ) : (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Device</th>
                <th>Status</th>
                <th>Last contact</th>
                <th>IP</th>
                <th>Library / firmware</th>
                <th>Token</th>
              </tr>
            </thead>
            <tbody>
              {project.devices.map((d) => (
                <tr key={d.id}>
                  <td>
                    {d.name || `Device ${d.id}`}
                    <div className="muted small">{[d.boardType, formatConnection(d.connectionType)].filter(Boolean).join(' · ')}</div>
                  </td>
                  <td><OnlineBadge online={d.online} /></td>
                  <td><When ts={lastContact(d)} /></td>
                  <td>{d.lastLoggedIP ?? '—'}</td>
                  <td>{[d.libraryVersion, d.firmwareVersion].map((v) => v ?? '—').join(' / ')}</td>
                  <td><DeviceToken email={email} device={d} onChanged={onChanged} /></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}

export function lastContact(d: DeviceInfo): number {
  return Math.max(d.dataReceivedAt, d.connectTime, d.disconnectTime);
}

function DeviceToken({ email, device, onChanged }: { email: string; device: DeviceInfo; onChanged: () => void }) {
  const run = useApiCall();
  const [token, setToken] = useState<string | null>();
  const [error, setError] = useState<string>();
  const [copied, setCopied] = useState(false);

  async function show() {
    setError(undefined);
    try {
      setToken((await run(() => api.deviceToken(email, device.projectId, device.id))).token);
    } catch (e) {
      setError(errorMessage(e));
    }
  }

  async function refresh() {
    const ok = window.confirm(
      `Generate a new token for "${device.name || device.id}"?\n` +
        'The current token stops working at once and the device is disconnected: ' +
        'the firmware will need the new token too.',
    );
    if (!ok) {
      return;
    }
    setError(undefined);
    try {
      setToken((await run(() => api.refreshDeviceToken(email, device.projectId, device.id))).token);
      onChanged();
    } catch (e) {
      setError(errorMessage(e));
    }
  }

  async function choose() {
    const value = window.prompt(
      `Token for "${device.name || device.id}" (8 to 64 characters: letters, digits, - and _).
`
        + 'Useful, for example, to restore the token already flashed in the firmware. '
        + 'The current token stops working.',
    );
    if (!value) {
      return;
    }
    setError(undefined);
    try {
      setToken((await run(() => api.setDeviceToken(email, device.projectId, device.id, value.trim()))).token);
      onChanged();
    } catch (e) {
      setError(errorMessage(e));
    }
  }

  async function copy() {
    if (token) {
      await navigator.clipboard.writeText(token);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 1500);
    }
  }

  return (
    <div className="token">
      {token === undefined ? (
        <button type="button" className="small" onClick={show} disabled={!device.hasToken}>Show</button>
      ) : (
        <>
          <code>{token ?? 'no token'}</code>
          {token && <button type="button" className="small" onClick={copy}>{copied ? 'Copied' : 'Copy'}</button>}
          <button type="button" className="small" onClick={() => setToken(undefined)}>Hide</button>
        </>
      )}
      <button type="button" className="small" onClick={refresh}>Regenerate</button>
      <button type="button" className="small" onClick={choose}>Set…</button>
      {error && <span className="error-text">{error}</span>}
    </div>
  );
}
