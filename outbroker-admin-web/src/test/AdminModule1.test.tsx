import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import App from '../App';
import { ADMIN_NAV_ITEMS } from '../config/navigation';

function jsonResponse(payload: unknown, status = 200): Response {
  return new Response(JSON.stringify(payload), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('OUTBROKER Admin Web Dashboard — Module 1', () => {
  beforeEach(() => {
    localStorage.clear();
    sessionStorage.clear();
    vi.restoreAllMocks();
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('renders Secure Admin Login with eye icon toggle, validates empty fields, and rejects non-Admin 403', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url.endsWith('/health')) {
        return jsonResponse({ success: true, message: 'OK', data: { status: 'UP', service: 'outbroker-api', version: '0.3.0' } });
      }
      if (url.endsWith('/admin/auth/setup-status')) {
        return jsonResponse({ success: true, message: 'OK', data: { setupRequired: false, envManaged: true, message: 'Ready' } });
      }
      if (url.endsWith('/admin/auth/login')) {
        return jsonResponse(
          { success: false, message: 'Access denied: Only accounts with the ADMIN role can sign in to the Admin Dashboard.', data: null },
          403
        );
      }
      return jsonResponse({ success: false, message: 'Not found', data: null }, 404);
    });

    const user = userEvent.setup();
    render(<App />);

    expect(await screen.findByText('Administrator Sign In')).toBeInTheDocument();

    // 1. Validation on empty submit
    await user.click(screen.getByTestId('admin-login-submit'));
    expect(await screen.findByText('Enter a valid administrator email address.')).toBeInTheDocument();
    expect(screen.getByText('Password is required.')).toBeInTheDocument();

    // 2. Password visibility eye icon toggle preserves entered text and does NOT trigger form submit
    const emailInput = screen.getByLabelText('Administrator Email');
    const passwordInput = screen.getByLabelText('Password') as HTMLInputElement;
    const eyeToggle = screen.getByTestId('admin-login-password-toggle');

    await user.type(emailInput, 'tenant@outbroker.in');
    await user.type(passwordInput, 'CustomerPass@1');

    expect(passwordInput.type).toBe('password');
    await user.click(eyeToggle);
    expect(passwordInput.type).toBe('text');
    expect(passwordInput.value).toBe('CustomerPass@1');
    await user.click(eyeToggle);
    expect(passwordInput.type).toBe('password');
    expect(passwordInput.value).toBe('CustomerPass@1');

    // Login endpoint was NOT called by toggling the eye icon
    expect(fetchMock.mock.calls.filter(([u]) => String(u).endsWith('/admin/auth/login'))).toHaveLength(0);

    // 3. Submitting non-Admin account shows 403 denial banner
    await user.click(screen.getByTestId('admin-login-submit'));
    expect(
      await screen.findByText(/Only accounts with the ADMIN role can sign in/i)
    ).toBeInTheDocument();
  });

  it('signs in valid ADMIN into protected 11-section shell, keeps tokens strictly in memory, navigates sections, and revokes on Sign Out', async () => {
    const logoutCalls: string[] = [];

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      if (url.endsWith('/health')) {
        return jsonResponse({ success: true, message: 'OK', data: { status: 'UP', service: 'outbroker-api', version: '0.3.0' } });
      }
      if (url.endsWith('/admin/auth/setup-status')) {
        return jsonResponse({ success: true, message: 'OK', data: { setupRequired: false, envManaged: false, message: 'Active' } });
      }
      if (url.endsWith('/admin/auth/login')) {
        return jsonResponse({
          success: true,
          message: 'Administrator signed in',
          data: {
            accessToken: 'jwt-admin-access-token',
            refreshToken: 'jwt-admin-refresh-token',
            tokenType: 'Bearer',
            audience: 'ADMIN_WEB',
            admin: {
              id: 1,
              fullName: 'Chief Admin',
              email: 'admin@outbroker.in',
              phone: '+91 9000000001',
              role: 'ADMIN',
              status: 'ACTIVE',
              city: 'Bengaluru',
            },
          },
        });
      }
      if (url.endsWith('/admin/dashboard/summary')) {
        return jsonResponse({
          success: true,
          message: 'Dashboard summary loaded',
          data: {
            totalProperties: 12,
            pendingApproval: 4,
            underReview: 2,
            approvedProperties: 5,
            rejectedProperties: 1,
            changesRequested: 0,
            documentsPendingVerification: 3,
            totalUsers: 28,
            recentPending: [],
          },
        });
      }
      if (url.includes('/admin/properties')) {
        return jsonResponse({
          success: true,
          message: 'Approval queue loaded',
          data: { content: [], page: 0, size: 10, totalElements: 0, totalPages: 1 },
        });
      }
      if (url.endsWith('/admin/auth/me')) {
        const authHeader = (init?.headers as Record<string, string>)?.Authorization;
        expect(authHeader).toBe('Bearer jwt-admin-access-token');
        return jsonResponse({
          success: true,
          message: 'Active administrator profile',
          data: {
            id: 1,
            fullName: 'Chief Admin',
            email: 'admin@outbroker.in',
            phone: '+91 9000000001',
            role: 'ADMIN',
            status: 'ACTIVE',
            city: 'Bengaluru',
          },
        });
      }
      if (url.endsWith('/admin/auth/logout')) {
        logoutCalls.push(url);
        return jsonResponse({ success: true, message: 'Administrator signed out', data: null });
      }
      return jsonResponse({ success: false, message: 'Not found', data: null }, 404);
    });

    const user = userEvent.setup();
    render(<App />);

    await screen.findByText('Administrator Sign In');
    await user.type(screen.getByLabelText('Administrator Email'), 'admin@outbroker.in');
    await user.type(screen.getByLabelText('Password'), 'AdminSecret@2026');
    await user.click(screen.getByTestId('admin-login-submit'));

    // Authenticated into Admin Dashboard
    expect(await screen.findByText('Welcome, Chief Admin')).toBeInTheDocument();

    // Tokens must NEVER be persisted to browser storage
    expect(localStorage.length).toBe(0);
    expect(sessionStorage.length).toBe(0);

    // Verify all ADMIN authenticated sidebar navigation sections exist
    for (const item of ADMIN_NAV_ITEMS.filter((nav) => !nav.moderatorOnly)) {
      expect(screen.getByTestId(`nav-${item.id}`)).toBeInTheDocument();
    }

    // Verify Session & API button hits /admin/auth/me with Bearer token
    await user.click(screen.getByTestId('verify-session-button'));
    expect(await screen.findByText(/Session verified with Spring Boot/i)).toBeInTheDocument();

    // Navigate to live Pending Properties Queue section and back to Dashboard
    await user.click(screen.getByTestId('nav-pending_properties'));
    expect(await screen.findByTestId('property-approval-queue-table')).toBeInTheDocument();
    await user.click(screen.getByTestId('nav-dashboard'));
    expect(await screen.findByText('Welcome, Chief Admin')).toBeInTheDocument();

    // Sign Out Confirmation modal revokes server session and returns to Admin Login
    await user.click(screen.getByTestId('topbar-logout-button'));
    expect(await screen.findByText('Sign Out of Admin Console?')).toBeInTheDocument();
    await user.click(screen.getByTestId('confirm-logout-button'));

    await waitFor(() => {
      expect(screen.getByText('Administrator Sign In')).toBeInTheDocument();
    });
    expect(logoutCalls).toHaveLength(1);
  });

  it('displays First-Run Initial Admin Setup when setupRequired is true and sends X-Admin-Setup-Secret header', async () => {
    let capturedSetupSecretHeader: string | undefined;

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      if (url.endsWith('/health')) {
        return jsonResponse({ success: true, message: 'OK', data: { status: 'UP', service: 'outbroker-api' } });
      }
      if (url.endsWith('/admin/auth/setup-status')) {
        return jsonResponse({
          success: true,
          message: 'OK',
          data: { setupRequired: true, envManaged: false, message: 'Setup required' },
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
      if (url.endsWith('/admin/auth/setup')) {
        capturedSetupSecretHeader = (init?.headers as Record<string, string>)?.['X-Admin-Setup-Secret'];
        return jsonResponse(
          {
            success: true,
            message: 'Initial administrator account created',
            data: {
              accessToken: 'jwt-first-admin',
              refreshToken: 'jwt-first-refresh',
              tokenType: 'Bearer',
              audience: 'ADMIN_WEB',
              admin: {
                id: 1,
                fullName: 'Founder Admin',
                email: 'founder@outbroker.in',
                phone: '+91 9876543210',
                role: 'ADMIN',
                status: 'ACTIVE',
                city: 'Bengaluru',
              },
            },
          },
          201
        );
      }
      return jsonResponse({ success: false, message: 'Not found', data: null }, 404);
    });

    const user = userEvent.setup();
    render(<App />);

    expect(await screen.findByText('Create Initial OUTBROKER Administrator')).toBeInTheDocument();

    await user.type(
      screen.getByLabelText('Deployment Setup Secret (X-Admin-Setup-Secret)'),
      'SuperSecretBootstrapToken2026!'
    );
    await user.type(screen.getByLabelText('Full Name'), 'Founder Admin');
    await user.type(screen.getByLabelText('Admin Email'), 'founder@outbroker.in');
    await user.type(screen.getByLabelText('Contact Phone'), '+91 9876543210');
    await user.type(screen.getByLabelText('Admin Password (min 8 characters)'), 'StrongAdmin#2026');
    await user.type(screen.getByLabelText('Confirm Password'), 'StrongAdmin#2026');

    await user.click(screen.getByTestId('admin-setup-submit'));
    expect(await screen.findByText('Welcome, Founder Admin')).toBeInTheDocument();
    expect(capturedSetupSecretHeader).toBe('SuperSecretBootstrapToken2026!');
  });
});
