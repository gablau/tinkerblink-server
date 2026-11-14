import { api } from '../api';
import { Badge, PageHeader, Status } from '../components';
import { formatBytes, formatDate, formatDuration } from '../format';
import { useLoad } from '../hooks';

function YesNo({ value, yes, no }: { value: boolean; yes: string; no: string }) {
  return <Badge kind={value ? 'on' : 'off'}>{value ? yes : no}</Badge>;
}

export function StatusPage() {
  const status = useLoad(api.status, []);
  const s = status.data;

  return (
    <>
      <PageHeader title="Server status">
        <button type="button" onClick={status.reload}>Refresh</button>
      </PageHeader>
      <Status loading={status.loading && !s} error={status.error} onRetry={status.reload} />
      {s && (
        <div className="columns">
          <section className="card">
            <h2>Server</h2>
            <dl className="facts">
              <dt>Version</dt>
              <dd>{s.version}</dd>
              <dt>Java</dt>
              <dd>{s.javaVersion}</dd>
              <dt>Started</dt>
              <dd>{formatDate(s.startedAt)} ({formatDuration(s.uptimeMillis)} ago)</dd>
              <dt>Memory</dt>
              <dd>{formatBytes(s.memoryUsedBytes)} of {formatBytes(s.memoryMaxBytes)}</dd>
            </dl>
          </section>
          <section className="card">
            <h2>Connections</h2>
            <dl className="facts">
              <dt>Users</dt>
              <dd>{s.users}</dd>
              <dt>Apps connected</dt>
              <dd>{s.appsConnected}</dd>
              <dt>Devices connected</dt>
              <dd>{s.devicesConnected}</dd>
            </dl>
          </section>
          <section className="card">
            <h2>Configuration</h2>
            <dl className="facts">
              <dt>Native TLS (OpenSSL)</dt>
              <dd>
                <YesNo value={s.nativeTls} yes="active" no="not available" />
                {!s.nativeTls && <div className="muted small">ESP8266 devices using TLS cannot connect.</div>}
              </dd>
              <dt>Native transport (epoll)</dt>
              <dd><YesNo value={s.nativeTransport} yes="active" no="no (NIO)" /></dd>
              <dt>Registration from the app</dt>
              <dd><YesNo value={!s.registrationAllowed} yes="closed" no="open" /></dd>
              <dt>Push notifications (ntfy)</dt>
              <dd><YesNo value={s.pushConfigured} yes="configured" no="not configured" /></dd>
              <dt>Database</dt>
              <dd>{s.databaseEnabled ? 'PostgreSQL' : 'files only'}</dd>
            </dl>
          </section>
        </div>
      )}
    </>
  );
}
