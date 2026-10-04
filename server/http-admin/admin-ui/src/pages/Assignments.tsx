import { useEffect, useState, type FormEvent } from 'react';
import { api, assignments, type AssignmentInfo, type ProjectInfo, type UserSummary } from '../api';
import { Badge, Message } from '../components';
import { errorMessage, href, useApiCall } from '../hooks';

function AccessBadge({ control }: { control: boolean }) {
  return <Badge kind={control ? 'info' : 'off'}>{control ? 'controllo' : 'solo visualizzazione'}</Badge>;
}

function projectLabel(a: AssignmentInfo): string {
  return a.projectName || `Progetto ${a.dashId}`;
}

/**
 * Projects of other users that this user sees in his app.
 */
export function AssignedToUser({ email, all, users, onChanged }: {
  email: string;
  all: AssignmentInfo[];
  users: UserSummary[];
  onChanged: () => void;
}) {
  const run = useApiCall();
  const [error, setError] = useState<string>();
  const mine = all.filter((a) => a.viewer === email);

  async function change(call: () => Promise<unknown>) {
    setError(undefined);
    try {
      await run(call);
      onChanged();
    } catch (e) {
      setError(errorMessage(e));
    }
  }

  return (
    <section className="card">
      <h2>Progetti di altri utenti assegnati</h2>
      <p className="muted">
        L'utente li vede nella sua app insieme ai suoi progetti, senza poterli modificare. Con "controllo" può
        usare pulsanti e comandi; con "solo visualizzazione" vede valori e grafici. Ogni modifica scollega la sua
        app, che si ricollega e ricarica i progetti.
      </p>
      {mine.length === 0 ? (
        <p className="muted">Nessun progetto assegnato.</p>
      ) : (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Progetto</th>
                <th>Proprietario</th>
                <th>Permesso</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {mine.map((a) => (
                <tr key={`${a.owner}/${a.dashId}`}>
                  <td>
                    {projectLabel(a)}
                    {!a.active && (
                      <div className="error-text">
                        Non visibile: progetto cancellato o id uguale a un progetto dell'utente.
                      </div>
                    )}
                  </td>
                  <td><a href={href({ page: 'user', email: a.owner })}>{a.owner}</a></td>
                  <td><AccessBadge control={a.control} /></td>
                  <td className="row-actions">
                    <button type="button" className="small"
                            onClick={() => change(() => assignments.assign(a.viewer, a.owner, a.dashId, !a.control))}>
                      {a.control ? 'Solo visualizzazione' : 'Dai il controllo'}
                    </button>
                    <button type="button" className="small danger"
                            onClick={() => change(() => assignments.remove(a.viewer, a.owner, a.dashId))}>
                      Revoca
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {error && <Message kind="error">{error}</Message>}
      <AssignForm viewer={email} users={users.filter((u) => u.email !== email && u.projects > 0)}
                  assigned={mine} onAssigned={onChanged} />
    </section>
  );
}

function AssignForm({ viewer, users, assigned, onAssigned }: {
  viewer: string;
  users: UserSummary[];
  assigned: AssignmentInfo[];
  onAssigned: () => void;
}) {
  const run = useApiCall();
  const [owner, setOwner] = useState('');
  const [projects, setProjects] = useState<ProjectInfo[]>();
  const [dashId, setDashId] = useState('');
  const [control, setControl] = useState(false);
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    setProjects(undefined);
    setDashId('');
    if (!owner) {
      return;
    }
    let current = true;
    run(() => api.projects(owner))
      .then((list) => current && setProjects(list))
      .catch((e: unknown) => current && setError(errorMessage(e)));
    return () => {
      current = false;
    };
  }, [owner, run]);

  const available = (projects ?? []).filter(
    (p) => !assigned.some((a) => a.owner === owner && a.dashId === p.id),
  );

  async function submit(event: FormEvent) {
    event.preventDefault();
    setBusy(true);
    setError(undefined);
    try {
      await run(() => assignments.assign(viewer, owner, Number(dashId), control));
      setDashId('');
      onAssigned();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  if (users.length === 0) {
    return <p className="muted">Nessun altro utente con progetti da assegnare.</p>;
  }
  return (
    <form className="form assign" onSubmit={submit}>
      <h3>Assegna un progetto</h3>
      <div className="grid">
        <label>
          Utente proprietario
          <select value={owner} onChange={(e) => setOwner(e.target.value)} required>
            <option value="">Scegli…</option>
            {users.map((u) => <option key={u.email} value={u.email}>{u.email}</option>)}
          </select>
        </label>
        <label>
          Progetto
          <select value={dashId} onChange={(e) => setDashId(e.target.value)} required disabled={!projects}>
            <option value="">{owner && !projects ? 'Caricamento…' : 'Scegli…'}</option>
            {available.map((p) => <option key={p.id} value={p.id}>{p.name || `Progetto ${p.id}`}</option>)}
          </select>
        </label>
      </div>
      <label className="check">
        <input type="checkbox" checked={control} onChange={(e) => setControl(e.target.checked)} />
        Controllo (può usare pulsanti e comandi dei device)
      </label>
      {error && <Message kind="error">{error}</Message>}
      <div className="actions">
        <button type="submit" className="primary" disabled={busy || !dashId}>Assegna</button>
      </div>
    </form>
  );
}

/**
 * Users who see a project of the owner (shown in the owner's project card).
 */
export function ProjectViewers({ owner, project, all, onChanged }: {
  owner: string;
  project: ProjectInfo;
  all: AssignmentInfo[];
  onChanged: () => void;
}) {
  const run = useApiCall();
  const [error, setError] = useState<string>();
  const viewers = all.filter((a) => a.owner === owner && a.dashId === project.id);
  if (viewers.length === 0) {
    return null;
  }

  async function revoke(a: AssignmentInfo) {
    if (!window.confirm(`Revocare a ${a.viewer} l'accesso a "${projectLabel(a)}"?`)) {
      return;
    }
    setError(undefined);
    try {
      await run(() => assignments.remove(a.viewer, a.owner, a.dashId));
      onChanged();
    } catch (e) {
      setError(errorMessage(e));
    }
  }

  return (
    <div className="viewers">
      <span className="muted">Assegnato a:</span>
      {viewers.map((a) => (
        <span key={a.viewer} className="viewer">
          <a href={href({ page: 'user', email: a.viewer })}>{a.viewer}</a> <AccessBadge control={a.control} />
          <button type="button" className="link" onClick={() => revoke(a)}>revoca</button>
        </span>
      ))}
      {error && <span className="error-text">{error}</span>}
    </div>
  );
}
