/*
 * OUTBROKER ADMIN – Security-First Service Worker
 *
 * Caching Policy:
 *  - Cache ONLY static, unauthenticated, same-origin app-shell assets.
 *  - NEVER cache /api/*, /cdn-cgi/*, non-GET requests, requests with Authorization
 *    or Cf-Access-Jwt-Assertion headers, or cross-origin requests (e.g. signed document URLs).
 *
 * Safe Update Policy:
 *  - NEVER call self.skipWaiting() automatically during install.
 *  - Wait until the admin explicitly confirms reload via { type: 'SKIP_WAITING' },
 *    which the app only permits when no approval/document/moderation/settings operation is active.
 */

const CACHE_VERSION = 'v1';
const SHELL_CACHE_NAME = `outbroker-admin-shell-${CACHE_VERSION}`;
const SHELL_CACHE_PREFIX = 'outbroker-admin-shell-';

const PRECACHE_URLS = [
  '/',
  '/index.html',
  '/icons/icon-192.png',
  '/icons/icon-512.png',
  '/icons/icon-maskable-512.png',
  '/icons/apple-touch-icon.png',
];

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

function isSensitiveOrBypassed(request) {
  if (!request || request.method !== 'GET') {
    return true;
  }

  if (
    request.headers &&
    (request.headers.has('Authorization') || request.headers.has('Cf-Access-Jwt-Assertion'))
  ) {
    return true;
  }

  let url;
  try {
    url = new URL(request.url);
  } catch {
    return true;
  }

  if (url.origin !== self.location.origin) {
    return true;
  }

  const pathname = url.pathname;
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

function isCacheableStaticAsset(url) {
  const pathname = url.pathname;
  if (pathname === '/' || pathname === '/index.html') {
    return true;
  }
  if (pathname.startsWith('/assets/') || pathname.startsWith('/icons/')) {
    return true;
  }
  return STATIC_ASSET_EXTENSIONS.some((ext) => pathname.endsWith(ext));
}

self.addEventListener('install', (event) => {
  // Intentionally do NOT call self.skipWaiting() here so an active approval operation
  // is never interrupted by a surprise reload.
  event.waitUntil(
    caches.open(SHELL_CACHE_NAME).then((cache) =>
      Promise.all(
        PRECACHE_URLS.map((assetUrl) =>
          cache.add(new Request(assetUrl, { cache: 'reload' })).catch(() => undefined)
        )
      )
    )
  );
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((keys) =>
        Promise.all(
          keys
            .filter((key) => key.startsWith(SHELL_CACHE_PREFIX) && key !== SHELL_CACHE_NAME)
            .map((key) => caches.delete(key))
        )
      )
      .then(() => self.clients.claim())
  );
});

self.addEventListener('message', (event) => {
  if (event.data && event.data.type === 'SKIP_WAITING') {
    self.skipWaiting();
  }
});

self.addEventListener('fetch', (event) => {
  const { request } = event;

  // Hard security bypass: never intercept or cache authenticated API, Cloudflare Access,
  // non-GET mutations, or cross-origin signed document URLs.
  if (isSensitiveOrBypassed(request)) {
    return;
  }

  const url = new URL(request.url);

  // Same-origin HTML navigation: network-first so Cloudflare Access and fresh shell always win;
  // fallback to cached /index.html only when completely offline.
  if (request.mode === 'navigate') {
    event.respondWith(
      fetch(request)
        .then((response) => {
          const contentType = response.headers.get('content-type') || '';
          if (response.ok && response.type === 'basic' && contentType.includes('text/html')) {
            const copy = response.clone();
            caches.open(SHELL_CACHE_NAME).then((cache) => cache.put('/index.html', copy)).catch(() => undefined);
          }
          return response;
        })
        .catch(() => caches.match('/index.html'))
    );
    return;
  }

  if (!isCacheableStaticAsset(url)) {
    return;
  }

  // Static versioned app-shell assets: cache-first with background refresh only for basic 200 responses.
  event.respondWith(
    caches.match(request).then((cached) => {
      if (cached) {
        return cached;
      }
      return fetch(request).then((response) => {
        if (response.ok && response.type === 'basic') {
          const copy = response.clone();
          caches.open(SHELL_CACHE_NAME).then((cache) => cache.put(request, copy)).catch(() => undefined);
        }
        return response;
      });
    })
  );
});
