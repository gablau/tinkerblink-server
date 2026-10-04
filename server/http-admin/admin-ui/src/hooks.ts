import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { ApiError } from './api';

// Routes live in the hash (#/utenti/luca%40example.com): the server only serves one page.
export type Route =
  | { page: 'users' }
  | { page: 'user'; email: string }
  | { page: 'devices' }
  | { page: 'status' }
  | { page: 'config' };

export function parseRoute(hash: string): Route {
  const parts = hash.replace(/^#\/?/, '').split('/').filter(Boolean);
  switch (parts[0]) {
    case 'utenti':
      return parts[1] ? { page: 'user', email: decodeURIComponent(parts[1]) } : { page: 'users' };
    case 'device':
      return { page: 'devices' };
    case 'stato':
      return { page: 'status' };
    case 'configurazione':
      return { page: 'config' };
    default:
      return { page: 'users' };
  }
}

export function href(route: Route): string {
  switch (route.page) {
    case 'users':
      return '#/utenti';
    case 'user':
      return `#/utenti/${encodeURIComponent(route.email)}`;
    case 'devices':
      return '#/device';
    case 'status':
      return '#/stato';
    case 'config':
      return '#/configurazione';
  }
}

export function useRoute(): Route {
  const [route, setRoute] = useState(() => parseRoute(window.location.hash));
  useEffect(() => {
    const onChange = () => setRoute(parseRoute(window.location.hash));
    window.addEventListener('hashchange', onChange);
    return () => window.removeEventListener('hashchange', onChange);
  }, []);
  return route;
}

// Called by every page when the API answers 401: the app shows the login again.
export const SessionContext = createContext<{ onUnauthorized: () => void }>({ onUnauthorized: () => {} });

export function errorMessage(e: unknown): string {
  return e instanceof Error ? e.message : String(e);
}

/**
 * Runs an API call, reporting a lost session to the app.
 * Returns the call wrapped so that pages can use it in their handlers too.
 */
export function useApiCall() {
  const { onUnauthorized } = useContext(SessionContext);
  return useCallback(
    async <T>(call: () => Promise<T>): Promise<T> => {
      try {
        return await call();
      } catch (e) {
        if (e instanceof ApiError && e.status === 401) {
          onUnauthorized();
        }
        throw e;
      }
    },
    [onUnauthorized],
  );
}

export interface Loaded<T> {
  data: T | undefined;
  error: string | undefined;
  loading: boolean;
  reload: () => void;
}

export function useLoad<T>(load: () => Promise<T>, deps: unknown[]): Loaded<T> {
  const run = useApiCall();
  const [data, setData] = useState<T>();
  const [error, setError] = useState<string>();
  const [loading, setLoading] = useState(true);
  const [version, setVersion] = useState(0);

  useEffect(() => {
    let current = true;
    setLoading(true);
    run(load)
      .then((value) => {
        if (current) {
          setData(value);
          setError(undefined);
        }
      })
      .catch((e: unknown) => {
        if (current) {
          setError(errorMessage(e));
        }
      })
      .finally(() => {
        if (current) {
          setLoading(false);
        }
      });
    return () => {
      current = false;
    };
  }, [...deps, version, run]);

  const reload = useCallback(() => setVersion((v) => v + 1), []);
  return { data, error, loading, reload };
}
