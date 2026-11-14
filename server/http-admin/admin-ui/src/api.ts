// Client of the admin API (docs/ADMIN-API.md). The session cookie is sent by the browser.

export interface SessionInfo {
  email: string;
}

export interface UserSummary {
  email: string;
  appName: string;
  name: string | null;
  isSuperAdmin: boolean;
  projects: number;
  devices: number;
  devicesOnline: number;
  lastLoggedAt: number;
  lastLoggedIP: string | null;
  lastModifiedTs: number;
  appsConnected: number;
}

export interface DeviceInfo {
  owner: string;
  projectId: number;
  projectName: string | null;
  id: number;
  name: string | null;
  boardType: string | null;
  connectionType: string | null;
  online: boolean;
  connectTime: number;
  disconnectTime: number;
  dataReceivedAt: number;
  lastLoggedIP: string | null;
  libraryVersion: string | null;
  firmwareVersion: string | null;
  hasToken: boolean;
}

export interface ProjectInfo {
  id: number;
  name: string | null;
  createdAt: number;
  updatedAt: number;
  widgets: number;
  isShared: boolean;
  devices: DeviceInfo[];
}

export interface ServerStatus {
  version: string;
  javaVersion: string;
  startedAt: number;
  uptimeMillis: number;
  memoryUsedBytes: number;
  memoryMaxBytes: number;
  users: number;
  appsConnected: number;
  devicesConnected: number;
  nativeTls: boolean;
  nativeTransport: boolean;
  registrationAllowed: boolean;
  pushConfigured: boolean;
  databaseEnabled: boolean;
}

export interface ConfigEntry {
  name: string;
  value: string;
  masked: boolean;
}

export interface NewUser {
  email: string;
  password: string;
  name: string;
  isSuperAdmin: boolean;
}

export class ApiError extends Error {
  readonly status: number;

  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}

// The server opens the panel at admin.rootPath (default /admin), and login, logout and the API
// live under it. "npm run dev" serves the page from /static/panel/ and proxies /admin instead.
function adminRoot(pathname: string): string {
  const path = pathname.replace(/\/+$/, '');
  return path === '' || path.startsWith('/static/') ? '/admin' : path;
}

const ROOT = adminRoot(window.location.pathname);

async function request<T>(method: string, path: string, body?: unknown): Promise<T> {
  const headers: Record<string, string> = {};
  if (method !== 'GET') {
    headers['X-Requested-With'] = 'blynk-admin';
  }
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  const response = await fetch(`${ROOT}/api${path}`, {
    method,
    headers,
    credentials: 'same-origin',
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  if (!response.ok) {
    const text = (await response.text()).trim();
    throw new ApiError(response.status, text || defaultMessage(response.status));
  }
  return (await response.json()) as T;
}

function defaultMessage(status: number): string {
  switch (status) {
    case 401:
      return 'Session expired: please log in again.';
    case 404:
      return 'Not found (it may have been deleted).';
    default:
      return `Server error (${status}).`;
  }
}

const user = (email: string) => `/users/${encodeURIComponent(email)}`;

export const api = {
  session: () => request<SessionInfo>('GET', '/session'),
  users: () => request<UserSummary[]>('GET', '/users'),
  createUser: (data: NewUser) => request<UserSummary>('POST', '/users', data),
  changePassword: (email: string, password: string) =>
    request<UserSummary>('PUT', `${user(email)}/password`, { password }),
  setSuperAdmin: (email: string, isSuperAdmin: boolean) =>
    request<UserSummary>('PUT', `${user(email)}/superadmin`, { isSuperAdmin }),
  deleteUser: (email: string) => request<SessionInfo>('DELETE', user(email)),
  projects: (email: string) => request<ProjectInfo[]>('GET', `${user(email)}/projects`),
  deviceToken: (email: string, projectId: number, deviceId: number) =>
    request<{ token: string | null }>('GET', `${user(email)}/projects/${projectId}/devices/${deviceId}/token`),
  setDeviceToken: (email: string, projectId: number, deviceId: number, token: string) =>
    request<{ token: string }>('PUT', `${user(email)}/projects/${projectId}/devices/${deviceId}/token`, { token }),
  refreshDeviceToken: (email: string, projectId: number, deviceId: number) =>
    request<{ token: string }>('POST', `${user(email)}/projects/${projectId}/devices/${deviceId}/token`),
  devices: () => request<DeviceInfo[]>('GET', '/devices'),
  status: () => request<ServerStatus>('GET', '/status'),
  config: () => request<ConfigEntry[]>('GET', '/config'),
};

/**
 * Login with the form of the server: it always answers with a redirect, so the outcome
 * is checked by asking for the session afterwards.
 */
export async function login(email: string, password: string): Promise<SessionInfo> {
  const normalized = email.trim().toLowerCase();
  const form = new URLSearchParams({ email: normalized, password: await loginHash(normalized, password) });
  await fetch(`${ROOT}/login`, { method: 'POST', body: form, credentials: 'same-origin' });
  try {
    return await api.session();
  } catch (e) {
    if (e instanceof ApiError && e.status === 401) {
      throw new ApiError(401, 'Wrong email or password, or the user is not an administrator.');
    }
    throw e;
  }
}

export async function logout(): Promise<void> {
  await fetch(`${ROOT}/logout`, { method: 'POST', credentials: 'same-origin' });
}

// Same hash the app sends: Base64(SHA-256(password + SHA-256(lowercase email)))
export async function loginHash(email: string, password: string): Promise<string> {
  const encoder = new TextEncoder();
  const emailHash = new Uint8Array(await crypto.subtle.digest('SHA-256', encoder.encode(email.toLowerCase())));
  const pass = encoder.encode(password);
  const data = new Uint8Array(pass.length + emailHash.length);
  data.set(pass);
  data.set(emailHash, pass.length);
  const hash = new Uint8Array(await crypto.subtle.digest('SHA-256', data));
  let binary = '';
  hash.forEach((b) => (binary += String.fromCharCode(b)));
  return btoa(binary);
}

export interface AssignmentInfo {
  viewer: string;
  owner: string;
  dashId: number;
  projectName: string | null;
  control: boolean;
  active: boolean;
}

export const assignments = {
  list: () => request<AssignmentInfo[]>('GET', '/assignments'),
  assign: (viewer: string, owner: string, dashId: number, control: boolean) =>
    request<AssignmentInfo>('POST', '/assignments', { viewer, owner, dashId, control }),
  remove: (viewer: string, owner: string, dashId: number) =>
    request<SessionInfo>(
      'DELETE',
      `/assignments/${encodeURIComponent(viewer)}/${encodeURIComponent(owner)}/${dashId}`,
    ),
};

export interface ShareLinkInfo {
  token: string;
  owner: string;
  dashId: number;
  projectName: string | null;
  name: string;
  control: boolean;
  createdAt: number;
  connected: number;
  url: string;
}

export const shareLinks = {
  list: () => request<ShareLinkInfo[]>('GET', '/sharelinks'),
  create: (owner: string, dashId: number, name: string, control: boolean) =>
    request<ShareLinkInfo>('POST', '/sharelinks', { owner, dashId, name, control }),
  remove: (token: string) => request<SessionInfo>('DELETE', `/sharelinks/${encodeURIComponent(token)}`),
  qrUrl: (token: string) => `${ROOT}/api/sharelinks/${encodeURIComponent(token)}/qr`,
};
