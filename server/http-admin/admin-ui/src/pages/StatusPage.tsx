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
      <PageHeader title="Stato del server">
        <button type="button" onClick={status.reload}>Aggiorna</button>
      </PageHeader>
      <Status loading={status.loading && !s} error={status.error} onRetry={status.reload} />
      {s && (
        <div className="columns">
          <section className="card">
            <h2>Server</h2>
            <dl className="facts">
              <dt>Versione</dt>
              <dd>{s.version}</dd>
              <dt>Java</dt>
              <dd>{s.javaVersion}</dd>
              <dt>Avviato</dt>
              <dd>{formatDate(s.startedAt)} ({formatDuration(s.uptimeMillis)} fa)</dd>
              <dt>Memoria</dt>
              <dd>{formatBytes(s.memoryUsedBytes)} su {formatBytes(s.memoryMaxBytes)}</dd>
            </dl>
          </section>
          <section className="card">
            <h2>Connessioni</h2>
            <dl className="facts">
              <dt>Utenti</dt>
              <dd>{s.users}</dd>
              <dt>App collegate</dt>
              <dd>{s.appsConnected}</dd>
              <dt>Device collegati</dt>
              <dd>{s.devicesConnected}</dd>
            </dl>
          </section>
          <section className="card">
            <h2>Configurazione</h2>
            <dl className="facts">
              <dt>TLS nativo (OpenSSL)</dt>
              <dd>
                <YesNo value={s.nativeTls} yes="attivo" no="non disponibile" />
                {!s.nativeTls && <div className="muted small">Gli ESP8266 in TLS non possono collegarsi.</div>}
              </dd>
              <dt>Trasporto nativo (epoll)</dt>
              <dd><YesNo value={s.nativeTransport} yes="attivo" no="no (NIO)" /></dd>
              <dt>Registrazione dall'app</dt>
              <dd><YesNo value={!s.registrationAllowed} yes="chiusa" no="aperta" /></dd>
              <dt>Notifiche push (ntfy)</dt>
              <dd><YesNo value={s.pushConfigured} yes="configurate" no="non configurate" /></dd>
              <dt>Database</dt>
              <dd>{s.databaseEnabled ? 'PostgreSQL' : 'solo file'}</dd>
            </dl>
          </section>
        </div>
      )}
    </>
  );
}
