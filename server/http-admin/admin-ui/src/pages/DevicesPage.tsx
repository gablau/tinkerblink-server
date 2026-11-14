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
      <PageHeader title="Devices">
        <button type="button" onClick={devices.reload}>Refresh</button>
      </PageHeader>
      <div className="filters">
        <input type="search" placeholder="Search by user, project, device, IP…" value={search}
               onChange={(e) => setSearch(e.target.value)} />
        <label className="check">
          <input type="checkbox" checked={onlyOnline} onChange={(e) => setOnlyOnline(e.target.checked)} />
          Online only
        </label>
        {devices.data && <span className="muted">{online} online of {devices.data.length}</span>}
      </div>
      <Status loading={devices.loading && !devices.data} error={devices.error} onRetry={devices.reload} />
      {devices.data && (
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Device</th>
                <th>Project</th>
                <th>User</th>
                <th>Status</th>
                <th>Last contact</th>
                <th>IP</th>
                <th>Library</th>
              </tr>
            </thead>
            <tbody>
              {shown.map((d) => (
                <tr key={`${d.owner}/${d.projectId}/${d.id}`}>
                  <td>
                    {d.name || `Device ${d.id}`}
                    <div className="muted small">{d.boardType ?? ''}</div>
                  </td>
                  <td>{d.projectName || `Project ${d.projectId}`}</td>
                  <td><a href={href({ page: 'user', email: d.owner })}>{d.owner}</a></td>
                  <td><OnlineBadge online={d.online} /></td>
                  <td><When ts={lastContact(d)} /></td>
                  <td>{d.lastLoggedIP ?? '—'}</td>
                  <td>{d.libraryVersion ?? '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
          {shown.length === 0 && <p className="muted">No devices.</p>}
        </div>
      )}
    </>
  );
}
