import { describe, expect, it } from 'vitest';
import { displayName, formatAgo, formatBytes, formatConnection, formatDate, formatDuration } from './format';
import { href, parseRoute, type Route } from './hooks';

describe('format', () => {
  const now = Date.UTC(2026, 10, 28, 12, 0, 0);

  it('shows times that never happened as never', () => {
    expect(formatDate(0)).toBe('never');
    expect(formatAgo(0, now)).toBe('never');
  });

  it('shows how long ago, in the largest unit', () => {
    expect(formatAgo(now - 30_000, now)).toBe('30 seconds ago');
    expect(formatAgo(now - 2 * 3600_000, now)).toBe('2 hours ago');
    expect(formatAgo(now - 24 * 3600_000, now)).toBe('yesterday');
    expect(formatAgo(now - 400 * 24 * 3600_000, now)).toBe('last year');
  });

  it('shows the uptime in days, hours and minutes', () => {
    expect(formatDuration(59_000)).toBe('0 min');
    expect(formatDuration((3 * 60 + 5) * 60_000)).toBe('3 h 5 min');
    expect(formatDuration((2 * 1440 + 1) * 60_000)).toBe('2 d 0 h 1 min');
  });

  it('shows memory in MB or GB', () => {
    expect(formatBytes(512 * 1024 * 1024)).toBe('512 MB');
    expect(formatBytes(1.5 * 1024 * 1024 * 1024)).toBe('1.5 GB');
  });

  it('shows the name only when it is not the email', () => {
    expect(displayName({ email: 'luca@example.com', name: 'luca@example.com' })).toBe('');
    expect(displayName({ email: 'luca@example.com', name: null })).toBe('');
    expect(displayName({ email: 'luca@example.com', name: 'Luca' })).toBe('Luca');
  });

  it('shows the connection type as the app does', () => {
    expect(formatConnection('WI_FI')).toBe('Wi-Fi');
    expect(formatConnection('SOMETHING_NEW')).toBe('SOMETHING_NEW');
    expect(formatConnection(null)).toBeNull();
  });
});

describe('routes', () => {
  it('reads back every route it writes, emails included', () => {
    const routes: Route[] = [
      { page: 'users' },
      { page: 'user', email: 'luca+home@example.com' },
      { page: 'devices' },
      { page: 'status' },
      { page: 'config' },
    ];
    for (const route of routes) {
      expect(parseRoute(href(route))).toEqual(route);
    }
  });

  it('opens the users for an empty or unknown address', () => {
    expect(parseRoute('')).toEqual({ page: 'users' });
    expect(parseRoute('#/')).toEqual({ page: 'users' });
    expect(parseRoute('#/nothing/here')).toEqual({ page: 'users' });
  });
});
