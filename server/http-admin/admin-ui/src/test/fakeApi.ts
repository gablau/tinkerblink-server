import { vi } from 'vitest';

/** A request the panel sent: path without the query, JSON or form body already parsed. */
export interface Call {
  method: string;
  path: string;
  headers: Record<string, string>;
  body: unknown;
}

/** An answer that is not a 200 with JSON, e.g. new Reply(401) or new Reply(400, 'User already exists.'). */
export class Reply {
  constructor(readonly status: number, readonly text = '') {}
}

type Route = unknown | ((call: Call) => unknown);

/**
 * Replaces fetch with a fake admin server. Routes are keyed by method and path under /admin, e.g.
 * 'GET /api/users' or 'POST /login', with the path encoded as the panel sends it
 * ('/api/users/luca%40example.com/projects'). A route gives the JSON to answer, a Reply, or a function
 * of the call returning one of them. Requests without a route get a 404.
 */
export function fakeApi(routes: Record<string, Route>) {
  const calls: Call[] = [];
  vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL, init: RequestInit = {}) => {
    const url = new URL(String(input), window.location.href);
    const headers = { ...(init.headers as Record<string, string> | undefined) };
    const call: Call = { method: init.method ?? 'GET', path: url.pathname, headers, body: parseBody(init.body) };
    calls.push(call);

    const key = `${call.method} ${url.pathname.replace(/^\/admin/, '')}`;
    if (!(key in routes)) {
      return new Response('', { status: 404 });
    }
    const route = routes[key];
    const result = typeof route === 'function' ? (route as (call: Call) => unknown)(call) : route;
    if (result instanceof Reply) {
      return new Response(result.text, { status: result.status });
    }
    return new Response(JSON.stringify(result), { status: 200, headers: { 'Content-Type': 'application/json' } });
  }));

  return {
    calls,
    /** the calls with this method whose path ends with the given text */
    find: (method: string, pathEnd: string) => calls.filter((c) => c.method === method && c.path.endsWith(pathEnd)),
  };
}

function parseBody(body: BodyInit | null | undefined): unknown {
  if (body instanceof URLSearchParams) {
    return Object.fromEntries(body);
  }
  return typeof body === 'string' ? JSON.parse(body) : body;
}
