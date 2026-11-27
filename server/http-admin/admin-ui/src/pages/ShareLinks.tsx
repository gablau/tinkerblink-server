import { useState, type FormEvent } from 'react';
import { shareLinks, type ProjectInfo, type ShareLinkInfo } from '../api';
import { Badge, Message } from '../components';
import { formatDate } from '../format';
import { errorMessage, useApiCall } from '../hooks';

/**
 * Personal share links of a project: who gets the QR sees the project in the app ("Login with QR"),
 * without an account. Shown in the owner's project card.
 */
export function ProjectShareLinks({ owner, project, all, onChanged }: {
  owner: string;
  project: ProjectInfo;
  all: ShareLinkInfo[];
  onChanged: () => void;
}) {
  const run = useApiCall();
  const links = all.filter((l) => l.owner === owner && l.dashId === project.id);
  const [creating, setCreating] = useState(false);
  const [shown, setShown] = useState<string>();
  const [error, setError] = useState<string>();

  async function revoke(link: ShareLinkInfo) {
    if (!window.confirm(`Revoke the link "${link.name}"? Anyone using it is disconnected at once.`)) {
      return;
    }
    setError(undefined);
    try {
      await run(() => shareLinks.remove(link.token));
      onChanged();
    } catch (e) {
      setError(errorMessage(e));
    }
  }

  return (
    <div className="share-links">
      <div className="share-links-head">
        <span className="muted">Share links{links.length === 0 ? ': none' : ''}</span>
        {!creating && (
          <button type="button" className="small" onClick={() => setCreating(true)}>New link…</button>
        )}
      </div>
      {creating && (
        <NewLinkForm owner={owner} project={project}
                     onCancel={() => setCreating(false)}
                     onCreated={(link) => {
                       setCreating(false);
                       setShown(link.token);
                       onChanged();
                     }} />
      )}
      {links.map((link) => (
        <div key={link.token} className="share-link">
          <div className="share-link-row">
            <strong>{link.name}</strong>
            <Badge kind={link.control ? 'info' : 'off'}>{link.control ? 'control' : 'view only'}</Badge>
            <span className="muted small">
              created {formatDate(link.createdAt)}
              {link.connected > 0 && ` · ${link.connected} apps connected now`}
            </span>
            <span className="row-actions">
              <button type="button" className="small"
                      onClick={() => setShown(shown === link.token ? undefined : link.token)}>
                {shown === link.token ? 'Hide QR' : 'Show QR'}
              </button>
              <button type="button" className="small danger" onClick={() => revoke(link)}>Revoke</button>
            </span>
          </div>
          {shown === link.token && <LinkQr link={link} />}
        </div>
      ))}
      {error && <Message kind="error">{error}</Message>}
    </div>
  );
}

function LinkQr({ link }: { link: ShareLinkInfo }) {
  const [copied, setCopied] = useState(false);

  async function copy() {
    await navigator.clipboard.writeText(link.url);
    setCopied(true);
    window.setTimeout(() => setCopied(false), 1500);
  }

  return (
    <div className="qr-box">
      <img src={shareLinks.qrUrl(link.token)} alt={`QR code of the link "${link.name}"`} width={220} height={220} />
      <div>
        <p>
          In the Blynk Legacy app, on the login screen, choose <strong>login with QR</strong> and scan the code:
          the project <strong>{link.projectName ?? link.dashId}</strong> opens without an account.
        </p>
        <p className="muted small">
          Anyone with the QR code can use it until you revoke it: send it only to the person it is for.
        </p>
        <code className="link-url">{link.url}</code>
        <div className="actions start">
          <button type="button" className="small" onClick={copy}>{copied ? 'Copied' : 'Copy link'}</button>
        </div>
      </div>
    </div>
  );
}

function NewLinkForm({ owner, project, onCancel, onCreated }: {
  owner: string;
  project: ProjectInfo;
  onCancel: () => void;
  onCreated: (link: ShareLinkInfo) => void;
}) {
  const run = useApiCall();
  const [name, setName] = useState('');
  const [control, setControl] = useState(true);
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    setBusy(true);
    setError(undefined);
    try {
      onCreated(await run(() => shareLinks.create(owner, project.id, name, control)));
    } catch (e) {
      setError(errorMessage(e));
      setBusy(false);
    }
  }

  return (
    <form className="form new-link" onSubmit={submit}>
      <label>
        Who the link is for
        <input value={name} onChange={(e) => setName(e.target.value)} maxLength={60} required autoFocus
               placeholder="E.g. Mum, Luca's phone" />
      </label>
      <label className="check">
        <input type="checkbox" checked={control} onChange={(e) => setControl(e.target.checked)} />
        Control (can use the buttons and commands of the devices)
      </label>
      {error && <Message kind="error">{error}</Message>}
      <div className="actions start">
        <button type="button" className="small" onClick={onCancel} disabled={busy}>Cancel</button>
        <button type="submit" className="small primary" disabled={busy}>Create link and QR code</button>
      </div>
    </form>
  );
}
