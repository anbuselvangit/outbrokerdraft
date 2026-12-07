/**
 * Security-first caching policy shared between unit tests and mirrored verbatim in public/sw.js.
 *
 * RULE: Only static, unauthenticated, same-origin app-shell assets may ever enter Cache Storage.
 * NEVER cache:
 *  - Any /api/* route (admin APIs, auth APIs, property dossiers, audit logs, signed URL lookups)
 *  - Any /cdn-cgi/* route (Cloudflare Access / Zero Trust session endpoints)
 *  - Any request carrying an Authorization or Cf-Access-Jwt-Assertion header
 *  - Any non-GET request (POST, PUT, PATCH, DELETE)
 *  - Any cross-origin request (including pre-signed S3/R2/GCS document URLs)
 *  - /sw.js or /manifest.webmanifest (must always revalidate from network)
 */

export interface CachePolicyRequestInput {
  url: string;
  origin: string;
  method?: string;
  mode?: string;
  hasAuthorizationHeader?: boolean;
  hasCfAccessHeader?: boolean;
}

const STATIC_ASSET_EXTENSIONS = [
  '.js',
  '.mjs',
  '.css',
  '.png',
  '.svg',
  '.ico',
  '.woff',
  '.woff2',
  '.ttf',
  '.webp',
];

const NEVER_CACHE_PREFIXES = ['/api/', '/cdn-cgi/'];
const NEVER_CACHE_EXACT_PATHS = ['/sw.js', '/manifest.webmanifest'];

export function isSensitiveOrBypassedRequest(input: CachePolicyRequestInput): boolean {
  const method = (input.method || 'GET').toUpperCase();
  if (method !== 'GET') {
    return true;
  }

  if (input.hasAuthorizationHeader || input.hasCfAccessHeader) {
    return true;
  }

  let parsed: URL;
  try {
    parsed = new URL(input.url, input.origin);
  } catch {
    return true;
  }

  if (parsed.origin !== input.origin) {
    return true;
  }

  const pathname = parsed.pathname;

  if (pathname === '/api' || pathname === '/cdn-cgi') {
    return true;
  }

  if (NEVER_CACHE_PREFIXES.some((prefix) => pathname.startsWith(prefix))) {
    return true;
  }

  if (NEVER_CACHE_EXACT_PATHS.includes(pathname)) {
    return true;
  }

  return false;
}

export function isStaticAppShellAsset(input: CachePolicyRequestInput): boolean {
  if (isSensitiveOrBypassedRequest(input)) {
    return false;
  }

  let parsed: URL;
  try {
    parsed = new URL(input.url, input.origin);
  } catch {
    return false;
  }

  const pathname = parsed.pathname;

  if (pathname === '/' || pathname === '/index.html') {
    return true;
  }

  if (pathname.startsWith('/assets/') || pathname.startsWith('/icons/')) {
    return true;
  }

  return STATIC_ASSET_EXTENSIONS.some((ext) => pathname.endsWith(ext));
}

export function isSameOriginNavigation(input: CachePolicyRequestInput): boolean {
  if (isSensitiveOrBypassedRequest(input)) {
    return false;
  }
  return input.mode === 'navigate';
}
