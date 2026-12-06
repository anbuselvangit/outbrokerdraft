/**
 * Formats server-generated UTC ISO timestamps into the Administrator's local timezone
 * and computes human-readable waiting durations without trusting client submission clocks.
 */

export function formatAdminDate(isoUtc?: string | null): string {
  if (!isoUtc) return '—';
  const date = new Date(isoUtc);
  if (Number.isNaN(date.getTime())) return '—';
  return new Intl.DateTimeFormat('en-GB', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
  }).format(date);
}

export function formatAdminTime(isoUtc?: string | null): string {
  if (!isoUtc) return '—';
  const date = new Date(isoUtc);
  if (Number.isNaN(date.getTime())) return '—';
  return new Intl.DateTimeFormat('en-US', {
    hour: '2-digit',
    minute: '2-digit',
    hour12: true,
  }).format(date);
}

export function formatAdminDateTime(isoUtc?: string | null): string {
  if (!isoUtc) return '—';
  return `${formatAdminDate(isoUtc)}, ${formatAdminTime(isoUtc)}`;
}

export function formatExactUtc(isoUtc?: string | null): string {
  if (!isoUtc) return '—';
  const date = new Date(isoUtc);
  if (Number.isNaN(date.getTime())) return '—';
  return `${date.toISOString().replace('T', ' ').slice(0, 19)} UTC`;
}

export function formatWaitingDuration(submittedAtIso?: string | null, nowMs: number = Date.now()): string {
  if (!submittedAtIso) return '—';
  const submittedMs = Date.parse(submittedAtIso);
  if (Number.isNaN(submittedMs)) return '—';
  const diffMinutes = Math.max(0, Math.floor((nowMs - submittedMs) / 60000));
  if (diffMinutes < 1) return 'Just now';
  if (diffMinutes < 60) return `${diffMinutes}m`;
  const totalHours = Math.floor(diffMinutes / 60);
  const remMinutes = diffMinutes % 60;
  if (totalHours < 24) {
    return remMinutes > 0 ? `${totalHours}h ${remMinutes}m` : `${totalHours}h`;
  }
  const days = Math.floor(totalHours / 24);
  const remHours = totalHours % 24;
  return remHours > 0 ? `${days}d ${remHours}h` : `${days}d`;
}

export function formatCurrencyInr(amount?: number | null): string {
  if (amount === undefined || amount === null) return '—';
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 0,
  }).format(amount);
}

export function formatFileSize(bytes?: number | null): string {
  if (!bytes || bytes <= 0) return '0 B';
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}
