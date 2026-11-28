import { useCallback, useEffect, useMemo, useState } from 'react';
import { api, ApiError, logout, type SessionInfo } from './api';
import { Logo, Status } from './components';
import { errorMessage, href, SessionContext, useRoute, type Route } from './hooks';
import { ConfigPage } from './pages/ConfigPage';
import { DevicesPage } from './pages/DevicesPage';
import { LoginPage } from './pages/LoginPage';
import { StatusPage } from './pages/StatusPage';
import { UserPage } from './pages/UserPage';
import { UsersPage } from './pages/UsersPage';

const MENU: { route: Route; label: string; active: Route['page'][] }[] = [
  { route: { page: 'users' }, label: 'Users', active: ['users', 'user'] },
  { route: { page: 'devices' }, label: 'Devices', active: ['devices'] },
  { route: { page: 'status' }, label: 'Status', active: ['status'] },
  { route: { page: 'config' }, label: 'Configuration', active: ['config'] },
];

export function App() {
  // undefined: still checking, null: not logged in
  const [session, setSession] = useState<SessionInfo | null>();
  const [error, setError] = useState<string>();
  const route = useRoute();

  useEffect(() => {
    api.session()
      .then(setSession)
      .catch((e: unknown) => {
        if (e instanceof ApiError && e.status === 401) {
          setSession(null);
        } else {
          setError(errorMessage(e));
        }
      });
  }, []);

  const onUnauthorized = useCallback(() => setSession(null), []);
  const context = useMemo(() => ({ onUnauthorized }), [onUnauthorized]);

  async function signOut() {
    await logout();
    setSession(null);
  }

  if (session === undefined) {
    return <main className="login"><Status loading={!error} error={error} /></main>;
  }
  if (session === null) {
    return <LoginPage onLogin={setSession} />;
  }

  return (
    <SessionContext.Provider value={context}>
      <header className="topbar">
        <span className="brand"><Logo size={28} />TinkerBlink · administration</span>
        <nav>
          {MENU.map((item) => (
            <a key={item.label} href={href(item.route)}
               className={item.active.includes(route.page) ? 'active' : undefined}>
              {item.label}
            </a>
          ))}
        </nav>
        <span className="who">
          {session.email}
          <button type="button" className="link" onClick={signOut}>Log out</button>
        </span>
      </header>
      <main className="content">
        <Page route={route} adminEmail={session.email} />
      </main>
    </SessionContext.Provider>
  );
}

function Page({ route, adminEmail }: { route: Route; adminEmail: string }) {
  switch (route.page) {
    case 'users':
      return <UsersPage />;
    case 'user':
      return <UserPage key={route.email} email={route.email} adminEmail={adminEmail} />;
    case 'devices':
      return <DevicesPage />;
    case 'status':
      return <StatusPage />;
    case 'config':
      return <ConfigPage />;
  }
}
