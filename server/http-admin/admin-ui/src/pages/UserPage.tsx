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
import { displayName, formatDate } from '../format';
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
        <Message kind="error">Utente non trovato.</Message>
        <p><a href={href({ page: 'users' })}>Torna agli utenti</a></p>
      </>
    );
  }

  return (
    <>
      <p className="breadcrumb"><a href={href({ page: 'users' })}>Utenti</a> ›</p>
      <PageHeader title={email}>
        <button type="button" onClick={() => { users.reload(); projects.reload(); assigned.reload(); links.reload(); }}>
          Aggiorna
        </button>
      </PageHeader>
      <Status loading={users.loading && !users.data} error={users.error} onRetry={users.reload} />

      {user && (
        <>
          <section className="card">
            <dl className="facts">
              <dt>Nome</dt>
              <dd>{displayName(user) || '—'}</dd>
              <dt>Permessi</dt>
              <dd>{user.isSuperAdmin ? <Badge kind="admin">amministratore</Badge> : 'utente'}</dd>
              <dt>Ultimo accesso dall'app</dt>
              <dd>
                <When ts={user.lastLoggedAt} />
                {user.lastLoggedIP && <span className="muted"> · {user.lastLoggedIP}</span>}
              </dd>
              <dt>App collegate ora</dt>
              <dd>{user.appsConnected}</dd>
              <dt>Ultima modifica del profilo</dt>
              <dd>{formatDate(user.lastModifiedTs)}</dd>
            </dl>
          </section>

          <div className="columns">
            <PasswordForm email={email} />
            <section className="card">
              <h2>Permessi e cancellazione</h2>
              <SuperAdminToggle user={user} isSelf={isSelf} onChanged={users.reload} />
              <DeleteUser email={email} isSelf={isSelf} />
            </section>
          </div>

          {assigned.data && users.data && (
            <AssignedToUser email={email} all={assigned.data} users={users.data} onChanged={assigned.reload} />
          )}
        </>
      )}

      <h2>Progetti</h2>
      <Status loading={projects.loading && !projects.data} error={projects.error} onRetry={projects.reload} />
      {projects.data?.length === 0 && <p className="muted">Nessun progetto.</p>}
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
      setResult({ kind: 'error', text: 'Le due password non coincidono.' });
      return;
    }
    setBusy(true);
    try {
      await run(() => api.changePassword(email, password));
      setPassword('');
      setRepeat('');
      setResult({ kind: 'ok', text: 'Password cambiata. Le app collegate devono accedere di nuovo.' });
    } catch (e) {
      setResult({ kind: 'error', text: errorMessage(e) });
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className="card form" onSubmit={submit}>
      <h2>Cambia password</h2>
      <label>
        Nuova password
        <input type="password" autoComplete="new-password" required minLength={MIN_PASSWORD}
               value={password} onChange={(e) => setPassword(e.target.value)} />
      </label>
      <label>
        Ripeti la password
        <input type="password" autoComplete="new-password" required minLength={MIN_PASSWORD}
               value={repeat} onChange={(e) => setRepeat(e.target.value)} />
      </label>
      <p className="muted">Le app dell'utente vengono scollegate; gli accessi condivisi restano.</p>
      {result && <Message kind={result.kind}>{result.text}</Message>}
      <div className="actions">
        <button type="submit" className="primary" disabled={busy}>Cambia password</button>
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
          ? 'Può entrare in questo pannello e gestire tutti gli utenti.'
          : 'Utente normale: non può entrare in questo pannello.'}
      </p>
      <button type="button" onClick={toggle} disabled={busy || (isSelf && user.isSuperAdmin)}
              title={isSelf ? 'Non puoi togliere i permessi a te stesso' : undefined}>
        {user.isSuperAdmin ? 'Togli permessi di amministratore' : 'Rendi amministratore'}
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
    return <p className="muted">Non puoi cancellare il tuo utente.</p>;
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
        <button type="button" className="danger" onClick={() => setOpen(true)}>Cancella utente…</button>
      </div>
    );
  }
  return (
    <form className="danger-zone" onSubmit={remove}>
      <p>
        Vengono chiuse tutte le connessioni, i token dei device e dei link condivisi smettono di funzionare e
        lo storico dei dati viene cancellato. Il file del profilo finisce nella cartella <code>deleted</code>.
      </p>
      <label>
        Scrivi l'email per confermare
        <input value={confirm} onChange={(e) => setConfirm(e.target.value)} autoFocus />
      </label>
      {error && <Message kind="error">{error}</Message>}
      <div className="actions">
        <button type="button" onClick={() => setOpen(false)} disabled={busy}>Annulla</button>
        <button type="submit" className="danger" disabled={busy || confirm.trim().toLowerCase() !== email}>
          Cancella definitivamente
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
        <h3>{project.name || `Progetto ${project.id}`}</h3>
        <span className="muted">
          id {project.id} · {project.widgets} widget · aggiornato {formatDate(project.updatedAt)}
        </span>
        {project.isShared && <Badge kind="info">condiviso</Badge>}
      </div>
      <ProjectViewers owner={email} project={project} all={assigned} onChanged={onChanged} />
      <ProjectShareLinks owner={email} project={project} all={links} onChanged={onChanged} />
      {project.devices.length === 0 ? (
        <p className="muted">Nessun device.</p>
      ) : (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Device</th>
                <th>Stato</th>
                <th>Ultimo contatto</th>
                <th>IP</th>
                <th>Libreria / firmware</th>
                <th>Token</th>
              </tr>
            </thead>
            <tbody>
              {project.devices.map((d) => (
                <tr key={d.id}>
                  <td>
                    {d.name || `Device ${d.id}`}
                    <div className="muted small">{[d.boardType, d.connectionType].filter(Boolean).join(' · ')}</div>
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
      `Generare un nuovo token per "${device.name || device.id}"?\n` +
        'Il token attuale smette subito di funzionare e il device viene scollegato: ' +
        'andrà aggiornato anche il firmware.',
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
      `Token da dare a "${device.name || device.id}" (da 8 a 64 caratteri: lettere, cifre, - e _).
`
        + 'Serve per esempio a rimettere il token già programmato nel firmware. Il token attuale smette di funzionare.',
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
        <button type="button" className="small" onClick={show} disabled={!device.hasToken}>Mostra</button>
      ) : (
        <>
          <code>{token ?? 'nessun token'}</code>
          {token && <button type="button" className="small" onClick={copy}>{copied ? 'Copiato' : 'Copia'}</button>}
          <button type="button" className="small" onClick={() => setToken(undefined)}>Nascondi</button>
        </>
      )}
      <button type="button" className="small" onClick={refresh}>Rigenera</button>
      <button type="button" className="small" onClick={choose}>Imposta…</button>
      {error && <span className="error-text">{error}</span>}
    </div>
  );
}
