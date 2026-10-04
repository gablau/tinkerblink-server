import type { ReactNode } from 'react';
import { formatAgo, formatDate } from './format';

export function Status({ loading, error, onRetry }: { loading?: boolean; error?: string; onRetry?: () => void }) {
  if (error) {
    return (
      <p className="alert error">
        {error}
        {onRetry && (
          <button type="button" className="link" onClick={onRetry}>
            Riprova
          </button>
        )}
      </p>
    );
  }
  return loading ? <p className="muted">Caricamento…</p> : null;
}

export function Message({ kind, children }: { kind: 'error' | 'ok'; children: ReactNode }) {
  return <p className={`alert ${kind}`}>{children}</p>;
}

export function Badge({ kind, children }: { kind: 'on' | 'off' | 'admin' | 'info'; children: ReactNode }) {
  return <span className={`badge ${kind}`}>{children}</span>;
}

export function OnlineBadge({ online }: { online: boolean }) {
  return <Badge kind={online ? 'on' : 'off'}>{online ? 'online' : 'offline'}</Badge>;
}

// date with the relative time as tooltip
export function When({ ts }: { ts: number }) {
  return <span title={formatDate(ts)}>{formatAgo(ts)}</span>;
}

export function PageHeader({ title, children }: { title: string; children?: ReactNode }) {
  return (
    <div className="page-header">
      <h1>{title}</h1>
      <div className="actions">{children}</div>
    </div>
  );
}
