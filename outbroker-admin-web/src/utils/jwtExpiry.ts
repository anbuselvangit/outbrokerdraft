/**
 * Decodes the `exp` (expiration) claim from a standard JWT in memory without external dependencies.
 * Returns the expiration timestamp in milliseconds, or `null` if the token is not a decodable JWT.
 */
export function getJwtExpiryMs(token: string | null | undefined): number | null {
  if (!token) return null;
  const parts = token.split('.');
  if (parts.length !== 3) return null;

  try {
    const base64Url = parts[1];
    const base64 = base64Url.replace(/-/g, '+').replace(/_/g, '/');
    const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), '=');

    let jsonString: string;
    if (typeof atob === 'function') {
      jsonString = atob(padded);
    } else {
      return null;
    }

    const payload = JSON.parse(jsonString) as { exp?: unknown };
    if (typeof payload.exp === 'number' && Number.isFinite(payload.exp)) {
      return payload.exp * 1000;
    }
    return null;
  } catch {
    return null;
  }
}

/**
 * Computes the delay (in milliseconds) before proactively refreshing a token.
 * Defaults to refreshing 60 seconds prior to JWT expiration.
 */
export function computeProactiveRefreshDelayMs(
  token: string | null | undefined,
  nowMs: number = Date.now(),
  leadTimeMs: number = 60_000
): number | null {
  const expMs = getJwtExpiryMs(token);
  if (expMs === null) return null;

  const remainingMs = expMs - nowMs - leadTimeMs;
  const MAX_TIMEOUT_MS = 2_147_483_647;
  if (remainingMs <= 0) {
    return 0;
  }
  return Math.min(remainingMs, MAX_TIMEOUT_MS);
}
