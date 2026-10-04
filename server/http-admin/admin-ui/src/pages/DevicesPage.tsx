import { useState } from 'react';
import { api } from '../api';
import { OnlineBadge, PageHeader, Status, When } from '../components';
import { href, useLoad } from '../hooks';
import { lastContact } from './UserPage';

export function DevicesPage() {
  const devices = useLoad(api.devices, []);
  const [onlyOnline, setOnlyOnline] = useState(false);
  const [search, setSearch] = useState('');

  const text = search.trim().toLowerCase();
  const shown = (devices.data ?? []).filter(
    (d) =>
      (!onlyOnline || d.online) &&
      (!text ||
        [d.owner, d.projectName, d.name, d.boardType, d.lastLoggedIP]
          .some((v) => v?.toLowerCase().includes(text))),
  );
  const online = devices.data?.filter((d) => d.online).length ?? 0;

  return (
    <>
      <PageHeader title="Device">
        <button type="button" onClick={devices.reload}>Aggiorna</button>
      </PageHeader>
      <div className="filters">
        <input type="search" placeholder="Cerca per utente, progetto, device, IP…" value={search}
               onChange={(e) => setSearch(e.target.value)} />
        <label className="check">
          <input type="checkbox" checked={onlyOnline} onChange={(e) => setOnlyOnline(e.target.checked)} />
          Solo online
        </label>
        {devices.data && <span className="muted">{online} online su {devices.data.length}</span>}
      </div>
      <Status loading={devices.loading && !devices.data} error={devices.error} onRetry={devices.reload} />
      {devices.data && (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Device</th>
                <th>Progetto</th>
                <th>Utente</th>
                <th>Stato</th>
                <th>Ultimo contatto</th>
                <th>IP</th>
                <th>Libreria</th>
              </tr>
            </thead>
            <tbody>
              {shown.map((d) => (
                <tr key={`${d.owner}/${d.projectId}/${d.id}`}>
                  <td>
                    {d.name || `Device ${d.id}`}
                    <div className="muted small">{d.boardType ?? ''}</div>
                  </td>
                  <td>{d.projectName || `Progetto ${d.projectId}`}</td>
                  <td><a href={href({ page: 'user', email: d.owner })}>{d.owner}</a></td>
                  <td><OnlineBadge online={d.online} /></td>
                  <td><When ts={lastContact(d)} /></td>
                  <td>{d.lastLoggedIP ?? '—'}</td>
                  <td>{d.libraryVersion ?? '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
          {shown.length === 0 && <p className="muted">Nessun device.</p>}
        </div>
      )}
    </>
  );
}
