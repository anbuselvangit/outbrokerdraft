import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import App from '../App';
import { ADMIN_NAV_ITEMS } from '../config/navigation';
import { apiRequest } from '../services/apiClient';
import { computeProactiveRefreshDelayMs, getJwtExpiryMs } from '../utils/jwtExpiry';
import {
  isSameOriginNavigation,
  isSensitiveOrBypassedRequest,
  isStaticAppShellAsset,
} from '../utils/swCachePolicy';

function jsonResponse(payload: unknown, status = 200): Response {
  return new Response(JSON.stringify(payload), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function makeFakeJwt(expSeconds: number): string {
  const header = btoa(JSON.stringify({ alg: 'HS256', typ: 'JWT' }))
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '');
  const payload = btoa(
    JSON.stringify({ sub: '1', role: 'ADMIN', aud: 'ADMIN_WEB', exp: expSeconds })
  )
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '');
  return `${header}.${payload}.signature`;
}

const ADMIN_PROFILE = {
  id: 1,
  fullName: 'Chief Admin',
  email: 'admin@outbroker.in',
  phone: '+91 9000000001',
  role: 'ADMIN',
  status: 'ACTIVE',
  city: 'Bengaluru',
  mustChangePassword: false,
};

const SAMPLE_QUEUE_ITEM = {
  propertyId: 301,
  title: 'Whitefield Garden Villa',
  submittedByName: 'Meera Owner',
  submitterId: 88,
  submitterRole: 'OWNER',
  propertyType: 'VILLA',
  purpose: 'SALE',
  priceAmount: 18500000,
  locality: 'Whitefield',
  city: 'Bengaluru',
  state: 'Karnataka',
  submittedAt: '2026-12-01T10:00:00Z',
  updatedAt: '2026-12-01T10:15:00Z',
  submissionCount: 1,
  documentCount: 1,
  verifiedDocumentCount: 0,
  pendingDocumentCount: 1,
  rejectedDocumentCount: 0,
  documentSummaryStatus: 'PENDING_VERIFICATION',
  imageCount: 3,
  status: 'PENDING_APPROVAL',
  assignedAdminId: null,
  assignedAdminName: null,
  version: 2,
};

const SAMPLE_DETAIL = {
  property: {
    id: 301,
    ownerId: 88,
    title: 'Whitefield Garden Villa',
    description: 'Private owner villa with gated security.',
    purpose: 'SALE',
    propertyType: 'VILLA',
    priceAmount: 18500000,
    depositAmount: 0,
    bhk: 4,
    bathrooms: 4,
    areaSqft: 2800,
    furnishing: 'SEMI_FURNISHED',
    city: 'Bengaluru',
    state: 'Karnataka',
    locality: 'Whitefield',
    address: 'ITPL Main Road, Whitefield',
    latitude: 12.9698,
    longitude: 77.75,
    status: 'PENDING_APPROVAL',
    verifiedBadge: false,
    locationVerified: true,
    rejectionReason: null,
    submittedAt: '2026-12-01T10:00:00Z',
    updatedAt: '2026-12-01T10:15:00Z',
    approvedAt: null,
    submissionCount: 1,
    version: 2,
  },
  amenities: ['Garden', 'Parking'],
  images: [],
  submitter: {
    id: 88,
    fullName: 'Meera Owner',
    email: 'meera.confidential@outbroker.in',
    phone: '+91 9988776655',
    role: 'OWNER',
    status: 'ACTIVE',
    city: 'Bengaluru',
    emailVerified: true,
    phoneVerified: true,
  },
  documents: [
    {
      id: 701,
      propertyId: 301,
      documentType: 'OWNERSHIP_DEED',
      fileName: 'confidential_whitefield_deed.pdf',
      mimeType: 'application/pdf',
      fileSizeBytes: 312000,
      uploaderId: 88,
      uploadedByName: 'Meera Owner',
      uploadedAt: '2026-12-01T10:05:00Z',
      verificationStatus: 'PENDING_VERIFICATION',
      verifiedByAdminId: null,
      verifiedByName: null,
      verifiedAt: null,
      rejectionReason: null,
      adminNote: null,
    },
  ],
  approvalHistory: [],
  documentHistory: [],
  gpsLogs: [],
};

function mockMatchMedia(isMobile: boolean) {
  Object.defineProperty(window, 'matchMedia', {
    writable: true,
    configurable: true,
    value: vi.fn().mockImplementation((query: string) => ({
      matches: query.includes('max-width: 767px') ? isMobile : false,
      media: query,
      onchange: null,
      addListener: vi.fn(),
      removeListener: vi.fn(),
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
      dispatchEvent: vi.fn(),
    })),
  });
}

describe('OUTBROKER ADMIN PWA — Security, Session Hardening, Safe Updates & Mobile UX', () => {
  beforeEach(() => {
    localStorage.clear();
    sessionStorage.clear();
    vi.restoreAllMocks();
    mockMatchMedia(false);
    Object.defineProperty(navigator, 'onLine', { value: true, configurable: true });
    // Clear any mocked serviceWorker between tests
    if ('serviceWorker' in navigator) {
      delete (navigator as unknown as Record<string, unknown>).serviceWorker;
    }
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('enforces security-first Service Worker cache policy (static app shell ONLY; never caches APIs, auth, Cloudflare, or signed documents)', () => {
    const origin = 'https://admin.outbroker.in';

    // Strictly bypassed / NEVER cached
    expect(
      isSensitiveOrBypassedRequest({
        url: `${origin}/api/v1/admin/properties`,
        origin,
        method: 'GET',
      })
    ).toBe(true);
    expect(
      isSensitiveOrBypassedRequest({
        url: `${origin}/api/v1/admin/documents/701/access`,
        origin,
        method: 'GET',
      })
    ).toBe(true);
    expect(
      isSensitiveOrBypassedRequest({
        url: `${origin}/api/v1/admin/auth/me`,
        origin,
        method: 'GET',
        hasAuthorizationHeader: true,
      })
    ).toBe(true);
    expect(
      isSensitiveOrBypassedRequest({
        url: `${origin}/cdn-cgi/access/logout`,
        origin,
        method: 'GET',
      })
    ).toBe(true);
    expect(
      isSensitiveOrBypassedRequest({
        url: `${origin}/assets/app.js`,
        origin,
        method: 'GET',
        hasCfAccessHeader: true,
      })
    ).toBe(true);
    expect(
      isSensitiveOrBypassedRequest({
        url: 'https://r2-private.outbroker.in/signed/deed.pdf?X-Amz-Signature=abc',
        origin,
        method: 'GET',
      })
    ).toBe(true);
    expect(
      isSensitiveOrBypassedRequest({
        url: `${origin}/assets/app.js`,
        origin,
        method: 'POST',
      })
    ).toBe(true);
    expect(
      isSensitiveOrBypassedRequest({
        url: `${origin}/sw.js`,
        origin,
        method: 'GET',
      })
    ).toBe(true);
    expect(
      isSensitiveOrBypassedRequest({
        url: `${origin}/manifest.webmanifest`,
        origin,
        method: 'GET',
      })
    ).toBe(true);

    // Static app shell assets ARE allowed
    expect(isStaticAppShellAsset({ url: `${origin}/`, origin, method: 'GET' })).toBe(true);
    expect(isStaticAppShellAsset({ url: `${origin}/index.html`, origin, method: 'GET' })).toBe(true);
    expect(isStaticAppShellAsset({ url: `${origin}/assets/index-abc123.js`, origin, method: 'GET' })).toBe(true);
    expect(isStaticAppShellAsset({ url: `${origin}/icons/icon-192.png`, origin, method: 'GET' })).toBe(true);
    expect(isSameOriginNavigation({ url: `${origin}/`, origin, method: 'GET', mode: 'navigate' })).toBe(true);
    expect(isSameOriginNavigation({ url: `${origin}/api/v1/admin/me`, origin, method: 'GET', mode: 'navigate' })).toBe(false);
  });

  it('captures Android beforeinstallprompt, enforces auth requirement even on install prompt, and never auto-authenticates standalone launches', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url.endsWith('/health')) {
        return jsonResponse({ success: true, message: 'OK', data: { status: 'UP', service: 'outbroker-api' } });
      }
      if (url.endsWith('/admin/auth/setup-status')) {
        return jsonResponse({ success: true, message: 'OK', data: { setupRequired: false, envManaged: true, message: 'Ready' } });
      }
      return jsonResponse({ success: false, message: 'Not found', data: null }, 404);
    });

    const user = userEvent.setup();
    render(<App />);

    expect(await screen.findByText('Administrator Sign In')).toBeInTheDocument();

    const promptSpy = vi.fn().mockResolvedValue(undefined);
    const installEvent = new Event('beforeinstallprompt') as Event & {
      platforms: string[];
      prompt: () => Promise<void>;
      userChoice: Promise<{ outcome: 'accepted' | 'dismissed'; platform: string }>;
    };
    installEvent.platforms = ['web'];
    installEvent.prompt = promptSpy;
    installEvent.userChoice = Promise.resolve({ outcome: 'accepted', platform: 'web' });

    act(() => {
      window.dispatchEvent(installEvent);
    });

    const installBanner = await screen.findByTestId('pwa-install-banner');
    expect(installBanner).toHaveTextContent(/Installing does not bypass Cloudflare Access/i);
    await user.click(screen.getByTestId('pwa-install-btn'));
    expect(promptSpy).toHaveBeenCalledTimes(1);
    // Still strictly gated behind Administrator Sign In
    expect(screen.getByText('Administrator Sign In')).toBeInTheDocument();
  });

  it('decodes JWT exp claim and proactively refreshes an expiring session before expiry', async () => {
    const nowSec = Math.floor(Date.now() / 1000);
    const expiringJwt = makeFakeJwt(nowSec + 30); // within 60s lead time -> refreshes immediately
    const freshJwt = makeFakeJwt(nowSec + 900); // 15 min

    expect(getJwtExpiryMs(expiringJwt)).toBe((nowSec + 30) * 1000);
    expect(computeProactiveRefreshDelayMs(expiringJwt, nowSec * 1000)).toBe(0);

    let refreshCount = 0;
    const seenCredentials: Array<RequestCredentials | undefined> = [];

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      seenCredentials.push(init?.credentials);
      if (url.endsWith('/health')) {
        return jsonResponse({ success: true, message: 'OK', data: { status: 'UP', service: 'outbroker-api' } });
      }
      if (url.endsWith('/admin/auth/setup-status')) {
        return jsonResponse({ success: true, message: 'OK', data: { setupRequired: false, envManaged: true, message: 'Ready' } });
      }
      if (url.endsWith('/admin/auth/login')) {
        return jsonResponse({
          success: true,
          message: 'Signed in',
          data: {
            accessToken: expiringJwt,
            refreshToken: 'refresh-token-1',
            tokenType: 'Bearer',
            audience: 'ADMIN_WEB',
            admin: ADMIN_PROFILE,
          },
        });
      }
      if (url.endsWith('/admin/auth/refresh')) {
        refreshCount += 1;
        return jsonResponse({
          success: true,
          message: 'Refreshed',
          data: {
            accessToken: freshJwt,
            refreshToken: 'refresh-token-2',
            tokenType: 'Bearer',
            audience: 'ADMIN_WEB',
            admin: ADMIN_PROFILE,
          },
        });
      }
      if (url.endsWith('/admin/dashboard/summary')) {
        return jsonResponse({
          success: true,
          message: 'OK',
          data: {
            totalProperties: 1,
            pendingApproval: 1,
            underReview: 0,
            approvedProperties: 0,
            rejectedProperties: 0,
            changesRequested: 0,
            documentsPendingVerification: 1,
            totalUsers: 2,
            recentPending: [],
          },
        });
      }
      return jsonResponse({ success: false, message: 'Not found', data: null }, 404);
    });

    const user = userEvent.setup();
    render(<App />);

    await screen.findByText('Administrator Sign In');
    await user.type(screen.getByLabelText('Administrator Email'), 'admin@outbroker.in');
    await user.type(screen.getByLabelText('Password'), 'AdminSecret@2026');
    await user.click(screen.getByTestId('admin-login-submit'));

    expect(await screen.findByText('Welcome, Chief Admin')).toBeInTheDocument();

    await waitFor(() => {
      expect(refreshCount).toBe(1);
    });

    // Cloudflare Access compatibility: every API request must send credentials: 'include'
    expect(seenCredentials.every((c) => c === 'include')).toBe(true);
    expect(localStorage.length).toBe(0);
    expect(sessionStorage.length).toBe(0);
  });

  it('deduplicates concurrent HTTP 401 responses into a single-flight refresh and retries each call once with rotated token', async () => {
    const nowSec = Math.floor(Date.now() / 1000);
    const initialJwt = makeFakeJwt(nowSec + 900);
    const rotatedJwt = makeFakeJwt(nowSec + 1800);

    let refreshCallCount = 0;

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      const authHeader = (init?.headers as Record<string, string>)?.Authorization;

      if (url.endsWith('/health')) {
        return jsonResponse({ success: true, message: 'OK', data: { status: 'UP', service: 'outbroker-api' } });
      }
      if (url.endsWith('/admin/auth/setup-status')) {
        return jsonResponse({ success: true, message: 'OK', data: { setupRequired: false, envManaged: true, message: 'Ready' } });
      }
      if (url.endsWith('/admin/auth/login')) {
        return jsonResponse({
          success: true,
          message: 'Signed in',
          data: {
            accessToken: initialJwt,
            refreshToken: 'refresh-1',
            tokenType: 'Bearer',
            audience: 'ADMIN_WEB',
            admin: ADMIN_PROFILE,
          },
        });
      }
      if (url.endsWith('/admin/dashboard/summary')) {
        return jsonResponse({
          success: true,
          message: 'OK',
          data: {
            totalProperties: 1,
            pendingApproval: 1,
            underReview: 0,
            approvedProperties: 0,
            rejectedProperties: 0,
            changesRequested: 0,
            documentsPendingVerification: 0,
            totalUsers: 1,
            recentPending: [],
          },
        });
      }
      if (url.endsWith('/admin/auth/refresh')) {
        refreshCallCount += 1;
        await new Promise((r) => setTimeout(r, 25));
        return jsonResponse({
          success: true,
          message: 'Refreshed',
          data: {
            accessToken: rotatedJwt,
            refreshToken: 'refresh-2',
            tokenType: 'Bearer',
            audience: 'ADMIN_WEB',
            admin: ADMIN_PROFILE,
          },
        });
      }
      if (url.endsWith('/admin/analytics') || url.endsWith('/admin/settings')) {
        if (authHeader === `Bearer ${initialJwt}`) {
          return jsonResponse({ success: false, message: 'Access token expired', data: null }, 401);
        }
        if (authHeader === `Bearer ${rotatedJwt}`) {
          return jsonResponse({ success: true, message: 'Recovered', data: { ok: true } });
        }
      }
      return jsonResponse({ success: false, message: 'Not found', data: null }, 404);
    });

    const user = userEvent.setup();
    render(<App />);

    await screen.findByText('Administrator Sign In');
    await user.type(screen.getByLabelText('Administrator Email'), 'admin@outbroker.in');
    await user.type(screen.getByLabelText('Password'), 'AdminSecret@2026');
    await user.click(screen.getByTestId('admin-login-submit'));
    await screen.findByText('Welcome, Chief Admin');

    // Trigger two concurrent authenticated API calls that both get HTTP 401
    const [res1, res2] = await Promise.all([
      apiRequest<{ ok: boolean }>('/admin/analytics', { accessToken: initialJwt }),
      apiRequest<{ ok: boolean }>('/admin/settings', { accessToken: initialJwt }),
    ]);

    expect(res1.data?.ok).toBe(true);
    expect(res2.data?.ok).toBe(true);
    // Single-flight guarantee: only ONE /admin/auth/refresh call occurred
    expect(refreshCallCount).toBe(1);
  });

  it('wipes all sensitive in-memory PropertyReviewPage data immediately on unrecoverable 401 and returns to AdminLoginPage', async () => {
    const nowSec = Math.floor(Date.now() / 1000);
    const validJwt = makeFakeJwt(nowSec + 900);
    let failDocAccessWith401 = false;

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url.endsWith('/health')) {
        return jsonResponse({ success: true, message: 'OK', data: { status: 'UP', service: 'outbroker-api' } });
      }
      if (url.endsWith('/admin/auth/setup-status')) {
        return jsonResponse({ success: true, message: 'OK', data: { setupRequired: false, envManaged: true, message: 'Ready' } });
      }
      if (url.endsWith('/admin/auth/login')) {
        return jsonResponse({
          success: true,
          message: 'Signed in',
          data: {
            accessToken: validJwt,
            refreshToken: 'refresh-revoked',
            tokenType: 'Bearer',
            audience: 'ADMIN_WEB',
            admin: ADMIN_PROFILE,
          },
        });
      }
      if (url.endsWith('/admin/dashboard/summary')) {
        return jsonResponse({
          success: true,
          message: 'OK',
          data: {
            totalProperties: 1,
            pendingApproval: 1,
            underReview: 0,
            approvedProperties: 0,
            rejectedProperties: 0,
            changesRequested: 0,
            documentsPendingVerification: 1,
            totalUsers: 2,
            recentPending: [SAMPLE_QUEUE_ITEM],
          },
        });
      }
      if (url.endsWith('/admin/properties/301')) {
        return jsonResponse({ success: true, message: 'Detail loaded', data: SAMPLE_DETAIL });
      }
      if (url.endsWith('/admin/documents/701/access') && failDocAccessWith401) {
        return jsonResponse({ success: false, message: 'Session revoked', data: null }, 401);
      }
      if (url.endsWith('/admin/auth/refresh')) {
        return jsonResponse({ success: false, message: 'Refresh token revoked', data: null }, 401);
      }
      return jsonResponse({ success: false, message: 'Not found', data: null }, 404);
    });

    const user = userEvent.setup();
    render(<App />);

    await screen.findByText('Administrator Sign In');
    await user.type(screen.getByLabelText('Administrator Email'), 'admin@outbroker.in');
    await user.type(screen.getByLabelText('Password'), 'AdminSecret@2026');
    await user.click(screen.getByTestId('admin-login-submit'));

    // Open Property Review Dossier with confidential owner email & deed filename
    await user.click(await screen.findByTestId('overview-review-btn-301'));
    expect(await screen.findByText('meera.confidential@outbroker.in')).toBeInTheDocument();
    expect(screen.getByText('confidential_whitefield_deed.pdf')).toBeInTheDocument();

    // Simulate backend revocation -> 401 + refresh fails -> immediate unmount & wipe
    failDocAccessWith401 = true;
    await user.click(screen.getByTestId('doc-view-btn-701'));

    expect(await screen.findByText('Administrator Sign In')).toBeInTheDocument();
    expect(screen.getByTestId('admin-session-notice')).toBeInTheDocument();
    expect(screen.queryByText('meera.confidential@outbroker.in')).not.toBeInTheDocument();
    expect(screen.queryByText('confidential_whitefield_deed.pdf')).not.toBeInTheDocument();
    expect(localStorage.length).toBe(0);
    expect(sessionStorage.length).toBe(0);
  });

  it('wipes in-memory state immediately on HTTP 403 Forbidden without attempting token refresh', async () => {
    const nowSec = Math.floor(Date.now() / 1000);
    const validJwt = makeFakeJwt(nowSec + 900);
    let refreshAttempted = false;

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url.endsWith('/health')) {
        return jsonResponse({ success: true, message: 'OK', data: { status: 'UP', service: 'outbroker-api' } });
      }
      if (url.endsWith('/admin/auth/setup-status')) {
        return jsonResponse({ success: true, message: 'OK', data: { setupRequired: false, envManaged: true, message: 'Ready' } });
      }
      if (url.endsWith('/admin/auth/login')) {
        return jsonResponse({
          success: true,
          message: 'Signed in',
          data: {
            accessToken: validJwt,
            refreshToken: 'refresh-1',
            tokenType: 'Bearer',
            audience: 'ADMIN_WEB',
            admin: ADMIN_PROFILE,
          },
        });
      }
      if (url.endsWith('/admin/dashboard/summary')) {
        return jsonResponse({
          success: true,
          message: 'OK',
          data: {
            totalProperties: 0,
            pendingApproval: 0,
            underReview: 0,
            approvedProperties: 0,
            rejectedProperties: 0,
            changesRequested: 0,
            documentsPendingVerification: 0,
            totalUsers: 1,
            recentPending: [],
          },
        });
      }
      if (url.includes('/admin/users')) {
        return jsonResponse(
          { success: false, message: 'Cloudflare Access verification failed.', data: null },
          403
        );
      }
      if (url.endsWith('/admin/auth/refresh')) {
        refreshAttempted = true;
        return jsonResponse({ success: false, message: 'Should not be called', data: null }, 401);
      }
      return jsonResponse({ success: false, message: 'Not found', data: null }, 404);
    });

    const user = userEvent.setup();
    render(<App />);

    await screen.findByText('Administrator Sign In');
    await user.type(screen.getByLabelText('Administrator Email'), 'admin@outbroker.in');
    await user.type(screen.getByLabelText('Password'), 'AdminSecret@2026');
    await user.click(screen.getByTestId('admin-login-submit'));
    await screen.findByText('Welcome, Chief Admin');

    // Navigating to Users triggers 403 -> immediate wipe, zero refresh attempts
    await user.click(screen.getByTestId('nav-users'));

    expect(await screen.findByText('Administrator Sign In')).toBeInTheDocument();
    expect(screen.getByTestId('admin-session-notice')).toHaveTextContent(/Cloudflare Access/i);
    expect(refreshAttempted).toBe(false);
  });

  it('defers PWA Service Worker reload while an approval decision modal is open and sends SKIP_WAITING only after closing it', async () => {
    const nowSec = Math.floor(Date.now() / 1000);
    const validJwt = makeFakeJwt(nowSec + 900);
    const postMessageSpy = vi.fn();

    const fakeWaitingWorker = {
      state: 'installed',
      postMessage: postMessageSpy,
      addEventListener: vi.fn(),
    } as unknown as ServiceWorker;

    const fakeRegistration = {
      waiting: fakeWaitingWorker,
      installing: null,
      update: vi.fn().mockResolvedValue(undefined),
      addEventListener: vi.fn(),
    } as unknown as ServiceWorkerRegistration;

    Object.defineProperty(navigator, 'serviceWorker', {
      configurable: true,
      value: {
        register: vi.fn().mockResolvedValue(fakeRegistration),
        controller: {},
        addEventListener: vi.fn(),
        removeEventListener: vi.fn(),
      },
    });

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url.endsWith('/health')) {
        return jsonResponse({ success: true, message: 'OK', data: { status: 'UP', service: 'outbroker-api' } });
      }
      if (url.endsWith('/admin/auth/setup-status')) {
        return jsonResponse({ success: true, message: 'OK', data: { setupRequired: false, envManaged: true, message: 'Ready' } });
      }
      if (url.endsWith('/admin/auth/login')) {
        return jsonResponse({
          success: true,
          message: 'Signed in',
          data: {
            accessToken: validJwt,
            refreshToken: 'refresh-1',
            tokenType: 'Bearer',
            audience: 'ADMIN_WEB',
            admin: ADMIN_PROFILE,
          },
        });
      }
      if (url.endsWith('/admin/dashboard/summary')) {
        return jsonResponse({
          success: true,
          message: 'OK',
          data: {
            totalProperties: 1,
            pendingApproval: 1,
            underReview: 0,
            approvedProperties: 0,
            rejectedProperties: 0,
            changesRequested: 0,
            documentsPendingVerification: 1,
            totalUsers: 2,
            recentPending: [SAMPLE_QUEUE_ITEM],
          },
        });
      }
      if (url.endsWith('/admin/properties/301')) {
        return jsonResponse({ success: true, message: 'Detail loaded', data: SAMPLE_DETAIL });
      }
      return jsonResponse({ success: false, message: 'Not found', data: null }, 404);
    });

    const user = userEvent.setup();
    render(<App />);

    await screen.findByText('Administrator Sign In');
    await user.type(screen.getByLabelText('Administrator Email'), 'admin@outbroker.in');
    await user.type(screen.getByLabelText('Password'), 'AdminSecret@2026');
    await user.click(screen.getByTestId('admin-login-submit'));

    // Waiting SW triggers update banner, initially enabled when idle
    expect(await screen.findByTestId('pwa-update-banner')).toBeInTheDocument();
    expect(screen.getByTestId('pwa-update-reload-btn')).not.toBeDisabled();

    // Open Property Review & open Approve modal -> Reload button MUST become disabled
    await user.click(await screen.findByTestId('overview-review-btn-301'));
    await screen.findByTestId('property-review-page');
    await user.click(screen.getByTestId('action-approve-property'));

    expect(screen.getByTestId('pwa-update-reload-btn')).toBeDisabled();
    expect(screen.getByTestId('pwa-update-deferred-reason')).toHaveTextContent(/paused/i);
    expect(postMessageSpy).not.toHaveBeenCalled();

    // Close modal -> Reload button re-enables and sends SKIP_WAITING on explicit click
    await user.click(screen.getByText('Cancel'));
    await waitFor(() => {
      expect(screen.getByTestId('pwa-update-reload-btn')).not.toBeDisabled();
    });

    await user.click(screen.getByTestId('pwa-update-reload-btn'));
    expect(postMessageSpy).toHaveBeenCalledWith({ type: 'SKIP_WAITING' });
  });

  it('renders mobile bottom navigation, 11-module drawer, mobile approval queue cards, and offline banner on Android phone viewports', async () => {
    mockMatchMedia(true);
    const nowSec = Math.floor(Date.now() / 1000);
    const validJwt = makeFakeJwt(nowSec + 900);

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url.endsWith('/health')) {
        return jsonResponse({ success: true, message: 'OK', data: { status: 'UP', service: 'outbroker-api' } });
      }
      if (url.endsWith('/admin/auth/setup-status')) {
        return jsonResponse({ success: true, message: 'OK', data: { setupRequired: false, envManaged: true, message: 'Ready' } });
      }
      if (url.endsWith('/admin/auth/login')) {
        return jsonResponse({
          success: true,
          message: 'Signed in',
          data: {
            accessToken: validJwt,
            refreshToken: 'refresh-1',
            tokenType: 'Bearer',
            audience: 'ADMIN_WEB',
            admin: ADMIN_PROFILE,
          },
        });
      }
      if (url.endsWith('/admin/dashboard/summary')) {
        return jsonResponse({
          success: true,
          message: 'OK',
          data: {
            totalProperties: 1,
            pendingApproval: 1,
            underReview: 0,
            approvedProperties: 0,
            rejectedProperties: 0,
            changesRequested: 0,
            documentsPendingVerification: 1,
            totalUsers: 2,
            recentPending: [SAMPLE_QUEUE_ITEM],
          },
        });
      }
      if (url.includes('/admin/properties?')) {
        return jsonResponse({
          success: true,
          message: 'Queue loaded',
          data: {
            content: [SAMPLE_QUEUE_ITEM],
            page: 0,
            size: 10,
            totalElements: 1,
            totalPages: 1,
          },
        });
      }
      return jsonResponse({ success: false, message: 'Not found', data: null }, 404);
    });

    const user = userEvent.setup();
    render(<App />);

    await screen.findByText('Administrator Sign In');
    await user.type(screen.getByLabelText('Administrator Email'), 'admin@outbroker.in');
    await user.type(screen.getByLabelText('Password'), 'AdminSecret@2026');
    await user.click(screen.getByTestId('admin-login-submit'));

    // Mobile Overview renders mobile pending cards + 5-item bottom nav bar
    expect(await screen.findByTestId('overview-pending-mobile-cards')).toBeInTheDocument();
    expect(screen.getByTestId('mobile-bottom-nav')).toBeInTheDocument();
    expect(screen.getByTestId('bottom-nav-dashboard')).toBeInTheDocument();
    expect(screen.getByTestId('bottom-nav-queue')).toBeInTheDocument();
    expect(screen.getByTestId('bottom-nav-reports')).toBeInTheDocument();
    expect(screen.getByTestId('bottom-nav-settings')).toBeInTheDocument();
    expect(screen.getByTestId('bottom-nav-more')).toBeInTheDocument();

    // Tap Queue in bottom nav -> renders mobile card layout instead of dense 15-col table
    await user.click(screen.getByTestId('bottom-nav-queue'));
    expect(await screen.findByTestId('property-approval-queue-mobile-cards')).toBeInTheDocument();
    expect(screen.queryByTestId('property-approval-queue-table')).not.toBeInTheDocument();
    expect(screen.getByText('PROP-301')).toBeInTheDocument();
    expect(screen.getByText('Whitefield Garden Villa')).toBeInTheDocument();

    // Tap More in bottom nav -> opens slide-over drawer with all 11 modules
    await user.click(screen.getByTestId('bottom-nav-more'));
    const drawer = await screen.findByTestId('mobile-nav-drawer');
    expect(drawer).toBeInTheDocument();
    for (const item of ADMIN_NAV_ITEMS.filter((nav) => !nav.moderatorOnly)) {
      expect(drawer.querySelector(`[data-testid="nav-${item.id}"]`)).not.toBeNull();
    }

    // Going offline triggers security-first offline warning banner
    act(() => {
      window.dispatchEvent(new Event('offline'));
    });
    expect(await screen.findByTestId('pwa-offline-banner')).toHaveTextContent(/never cached offline/i);
  });
});
