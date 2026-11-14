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
      <PageHeader title="Configuration">
        <button type="button" onClick={config.reload}>Refresh</button>
      </PageHeader>
      <p className="muted">
        Values in use by the server, read-only. To change them, edit <code>server.properties</code> and restart.
        Passwords and tokens are hidden.
      </p>
      <div className="filters">
        <input type="search" placeholder="Search…" value={search} onChange={(e) => setSearch(e.target.value)} />
      </div>
      <Status loading={config.loading && !config.data} error={config.error} onRetry={config.reload} />
      {config.data && (
        <div className="table-wrap">
          <table className="config">
            <thead>
              <tr>
                <th>Property</th>
                <th>Value</th>
              </tr>
            </thead>
            <tbody>
              {shown.map((c) => (
                <tr key={c.name}>
                  <td><code>{c.name}</code></td>
                  <td>
                    {c.value === '' ? <span className="muted">empty</span> : <code>{c.value}</code>}{' '}
                    {c.masked && <Badge kind="info">secret</Badge>}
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
