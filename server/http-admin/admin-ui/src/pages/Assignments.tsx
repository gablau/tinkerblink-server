import { useEffect, useState, type FormEvent } from 'react';
import { api, assignments, type AssignmentInfo, type ProjectInfo, type UserSummary } from '../api';
import { Badge, Message } from '../components';
import { errorMessage, href, useApiCall } from '../hooks';

function AccessBadge({ control }: { control: boolean }) {
  return <Badge kind={control ? 'info' : 'off'}>{control ? 'control' : 'view only'}</Badge>;
}

function projectLabel(a: AssignmentInfo): string {
  return a.projectName || `Project ${a.dashId}`;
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
      <h2>Assigned projects of other users</h2>
      <p className="muted">
        The user sees them in the app next to their own projects, without being able to edit them. With "control"
        they can use buttons and commands; with "view only" they see values and charts. Every change disconnects
        their app, which reconnects and reloads the projects.
      </p>
      {mine.length === 0 ? (
        <p className="muted">No assigned projects.</p>
      ) : (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Project</th>
                <th>Owner</th>
                <th>Access</th>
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
                        Not visible: project deleted, or same id as one of the user's projects.
                      </div>
                    )}
                  </td>
                  <td><a href={href({ page: 'user', email: a.owner })}>{a.owner}</a></td>
                  <td><AccessBadge control={a.control} /></td>
                  <td className="row-actions">
                    <button type="button" className="small"
                            onClick={() => change(() => assignments.assign(a.viewer, a.owner, a.dashId, !a.control))}>
                      {a.control ? 'View only' : 'Give control'}
                    </button>
                    <button type="button" className="small danger"
                            onClick={() => change(() => assignments.remove(a.viewer, a.owner, a.dashId))}>
                      Revoke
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
    return <p className="muted">No other users with projects to assign.</p>;
  }
  return (
    <form className="form assign" onSubmit={submit}>
      <h3>Assign a project</h3>
      <div className="grid">
        <label>
          Owner
          <select value={owner} onChange={(e) => setOwner(e.target.value)} required>
            <option value="">Choose…</option>
            {users.map((u) => <option key={u.email} value={u.email}>{u.email}</option>)}
          </select>
        </label>
        <label>
          Project
          <select value={dashId} onChange={(e) => setDashId(e.target.value)} required disabled={!projects}>
            <option value="">{owner && !projects ? 'Loading…' : 'Choose…'}</option>
            {available.map((p) => <option key={p.id} value={p.id}>{p.name || `Project ${p.id}`}</option>)}
          </select>
        </label>
      </div>
      <label className="check">
        <input type="checkbox" checked={control} onChange={(e) => setControl(e.target.checked)} />
        Control (can use the buttons and commands of the devices)
      </label>
      {error && <Message kind="error">{error}</Message>}
      <div className="actions">
        <button type="submit" className="primary" disabled={busy || !dashId}>Assign</button>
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
    if (!window.confirm(`Revoke the access of ${a.viewer} to "${projectLabel(a)}"?`)) {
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
      <span className="muted">Assigned to:</span>
      {viewers.map((a) => (
        <span key={a.viewer} className="viewer">
          <a href={href({ page: 'user', email: a.viewer })}>{a.viewer}</a> <AccessBadge control={a.control} />
          <button type="button" className="link" onClick={() => revoke(a)}>revoke</button>
        </span>
      ))}
      {error && <span className="error-text">{error}</span>}
    </div>
  );
}
