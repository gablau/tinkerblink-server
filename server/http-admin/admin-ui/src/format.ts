// en-GB: English text with day/month order and a 24-hour clock
const dateTime = new Intl.DateTimeFormat('en-GB', { dateStyle: 'short', timeStyle: 'short' });
const relative = new Intl.RelativeTimeFormat('en-GB', { numeric: 'auto' });

export function formatDate(ts: number): string {
  return ts > 0 ? dateTime.format(new Date(ts)) : 'never';
}

export function formatAgo(ts: number, now = Date.now()): string {
  if (ts <= 0) {
    return 'never';
  }
  const seconds = Math.round((ts - now) / 1000);
  const steps: [number, Intl.RelativeTimeFormatUnit][] = [
    [60, 'second'],
    [60, 'minute'],
    [24, 'hour'],
    [30, 'day'],
    [12, 'month'],
  ];
  let value = seconds;
  for (const [size, unit] of steps) {
    if (Math.abs(value) < size) {
      return relative.format(value, unit);
    }
    value = Math.round(value / size);
  }
  return relative.format(value, 'year');
}

export function formatDuration(millis: number): string {
  const minutes = Math.floor(millis / 60000);
  const days = Math.floor(minutes / 1440);
  const hours = Math.floor((minutes % 1440) / 60);
  const parts = [];
  if (days > 0) {
    parts.push(`${days} d`);
  }
  if (days > 0 || hours > 0) {
    parts.push(`${hours} h`);
  }
  parts.push(`${minutes % 60} min`);
  return parts.join(' ');
}

export function formatBytes(bytes: number): string {
  const mb = bytes / (1024 * 1024);
  return mb >= 1024 ? `${(mb / 1024).toFixed(1)} GB` : `${Math.round(mb)} MB`;
}

// users registered from the app get their email as name: show it only when it says something more
export function displayName(user: { name: string | null; email: string }): string {
  return user.name && user.name !== user.email ? user.name : '';
}

const CONNECTION_LABELS: Record<string, string> = {
  ETHERNET: 'Ethernet',
  WI_FI: 'Wi-Fi',
  USB: 'USB',
  BLUETOOTH: 'Bluetooth',
  BLE: 'BLE',
  GSM: 'GSM',
};

/** Connection type as the app shows it (the API returns the enum name, e.g. WI_FI). */
export function formatConnection(type: string | null): string | null {
  return type ? CONNECTION_LABELS[type] ?? type : null;
}
