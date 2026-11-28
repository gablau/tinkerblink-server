import type { AssignmentInfo, DeviceInfo, ProjectInfo, ShareLinkInfo, UserSummary } from '../api';

// Answers of the admin API with plausible defaults; each test sets only what it looks at.

export function user(fields: Partial<UserSummary> & { email: string }): UserSummary {
  return {
    appName: 'Blynk',
    name: fields.email,
    isSuperAdmin: false,
    projects: 0,
    devices: 0,
    devicesOnline: 0,
    lastLoggedAt: 0,
    lastLoggedIP: null,
    lastModifiedTs: 0,
    appsConnected: 0,
    ...fields,
  };
}

export function device(fields: Partial<DeviceInfo>): DeviceInfo {
  return {
    owner: 'luca@example.com',
    projectId: 1,
    projectName: 'Home',
    id: 0,
    name: 'Boiler',
    boardType: 'ESP8266',
    connectionType: 'WI_FI',
    online: false,
    connectTime: 0,
    disconnectTime: 0,
    dataReceivedAt: 0,
    lastLoggedIP: null,
    libraryVersion: '0.6.1',
    firmwareVersion: null,
    hasToken: true,
    ...fields,
  };
}

export function project(fields: Partial<ProjectInfo>): ProjectInfo {
  return {
    id: 1,
    name: 'Home',
    createdAt: 0,
    updatedAt: 0,
    widgets: 4,
    isShared: false,
    devices: [],
    ...fields,
  };
}

export function assignment(fields: Partial<AssignmentInfo>): AssignmentInfo {
  return {
    viewer: 'anna@example.com',
    owner: 'luca@example.com',
    dashId: 1,
    projectName: 'Home',
    control: true,
    active: true,
    ...fields,
  };
}

export function shareLink(fields: Partial<ShareLinkInfo>): ShareLinkInfo {
  return {
    token: 'ShareToken01',
    owner: 'luca@example.com',
    dashId: 1,
    projectName: 'Home',
    name: 'Mum',
    control: true,
    createdAt: 0,
    connected: 0,
    url: 'https://blynk.example.com/share/ShareToken01',
    ...fields,
  };
}
