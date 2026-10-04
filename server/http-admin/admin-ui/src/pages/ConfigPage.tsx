import { useState } from 'react';
import { api } from '../api';
import { Badge, PageHeader, Status } from '../components';
import { useLoad } from '../hooks';

export function ConfigPage() {
  const config = useLoad(api.config, []);
  const [search, setSearch] = useState('');
  const text = search.trim().toLowerCase();
  const shown = (config.data ?? []).filter(
    (c) => !text || c.name.toLowerCase().includes(text) || (!c.masked && c.value.toLowerCase().includes(text)),
  );

  return (
    <>
      <PageHeader title="Configurazione">
        <button type="button" onClick={config.reload}>Aggiorna</button>
      </PageHeader>
      <p className="muted">
        Valori in uso nel server, in sola lettura. Per cambiarli modifica <code>server.properties</code> e riavvia.
        Le password e i token sono nascosti.
      </p>
      <div className="filters">
        <input type="search" placeholder="Cerca…" value={search} onChange={(e) => setSearch(e.target.value)} />
      </div>
      <Status loading={config.loading && !config.data} error={config.error} onRetry={config.reload} />
      {config.data && (
        <div className="table-wrap">
          <table className="config">
            <thead>
              <tr>
                <th>Proprietà</th>
                <th>Valore</th>
              </tr>
            </thead>
            <tbody>
              {shown.map((c) => (
                <tr key={c.name}>
                  <td><code>{c.name}</code></td>
                  <td>
                    {c.value === '' ? <span className="muted">vuoto</span> : <code>{c.value}</code>}{' '}
                    {c.masked && <Badge kind="info">segreto</Badge>}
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
