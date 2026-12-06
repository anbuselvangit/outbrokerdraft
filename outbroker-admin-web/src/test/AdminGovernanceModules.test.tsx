import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import App from '../App';

function jsonResponse(payload: unknown, status = 200): Response {
  return new Response(JSON.stringify(payload), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('OUTBROKER Admin Web Dashboard — All 11 Modules, Governance, UTC & Soft-Delete', () => {
  beforeEach(() => {
    localStorage.clear();
    sessionStorage.clear();
    vi.restoreAllMocks();
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('exercises Users (6 canonical roles), Reported Properties, Analytics, Activity Logs, Settings + Password Rotation, and Review GPS + Soft-Delete', async () => {
    let mustChangePassword = true;
    let userStatus = 'ACTIVE';
    let reportStatus = 'OPEN';
    let geofenceVal = '50';
    let propStatus = 'PENDING_APPROVAL';
    let propDeletedAt: string | null = null;
    let propDeletionReason: string | null = null;

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      const method = (init?.method ?? 'GET').toUpperCase();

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
            accessToken: 'jwt-admin-token',
            refreshToken: 'jwt-admin-refresh',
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
              mustChangePassword,
            },
          },
        });
      }
      if (url.endsWith('/admin/auth/change-password') && method === 'POST') {
        mustChangePassword = false;
        return jsonResponse({
          success: true,
          message: 'Password rotated',
          data: {
            accessToken: 'jwt-admin-token-rotated',
            refreshToken: 'jwt-admin-refresh-rotated',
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
              mustChangePassword: false,
            },
          },
        });
      }
      if (url.endsWith('/admin/dashboard/summary')) {
        return jsonResponse({
          success: true,
          message: 'Summary loaded',
          data: {
            totalProperties: 5,
            pendingApproval: 1,
            underReview: 0,
            approvedProperties: 3,
            rejectedProperties: 1,
            changesRequested: 0,
            documentsPendingVerification: 1,
            totalUsers: 6,
            recentPending: [
              {
                propertyId: 202,
                title: 'Indiranagar Villa',
                submittedByName: 'Priya Seller',
                submitterId: 12,
                submitterRole: 'SELLER',
                propertyType: 'VILLA',
                purpose: 'SALE',
                priceAmount: 25000000,
                locality: 'Indiranagar',
                city: 'Bengaluru',
                state: 'Karnataka',
                submittedAt: '2026-12-01T08:30:00Z',
                updatedAt: '2026-12-01T08:35:00Z',
                submissionCount: 1,
                documentCount: 1,
                verifiedDocumentCount: 1,
                pendingDocumentCount: 0,
                rejectedDocumentCount: 0,
                documentSummaryStatus: 'VERIFIED',
                imageCount: 2,
                status: propStatus,
                version: 1,
              },
            ],
          },
        });
      }
      if (url.includes('/admin/users') && method === 'GET') {
        return jsonResponse({
          success: true,
          message: 'Users loaded',
          data: {
            content: [
              {
                id: 1,
                fullName: 'Chief Admin',
                email: 'admin@outbroker.in',
                phone: '+910000000001',
                role: 'ADMIN',
                status: 'ACTIVE',
                city: 'Bengaluru',
                emailVerified: true,
                phoneVerified: true,
                mustChangePassword,
                createdAt: '2026-11-01T00:00:00Z',
                updatedAt: '2026-11-01T00:00:00Z',
              },
              {
                id: 12,
                fullName: 'Priya Seller',
                email: 'seller@outbroker.in',
                phone: '+919876543211',
                role: 'SELLER',
                status: userStatus,
                city: 'Bengaluru',
                emailVerified: true,
                phoneVerified: true,
                mustChangePassword: false,
                createdAt: '2026-11-15T10:20:00Z',
                updatedAt: '2026-11-15T10:20:00Z',
              },
            ],
            page: 0,
            size: 15,
            totalElements: 2,
            totalPages: 1,
          },
        });
      }
      if (url.endsWith('/admin/users/12/status') && method === 'PATCH') {
        userStatus = 'SUSPENDED';
        return jsonResponse({
          success: true,
          message: 'User updated',
          data: {
            id: 12,
            fullName: 'Priya Seller',
            email: 'seller@outbroker.in',
            phone: '+919876543211',
            role: 'SELLER',
            status: 'SUSPENDED',
            city: 'Bengaluru',
            emailVerified: true,
            phoneVerified: true,
            mustChangePassword: false,
            createdAt: '2026-11-15T10:20:00Z',
            updatedAt: '2026-12-01T12:00:00Z',
          },
        });
      }
      if (url.includes('/admin/reports') && method === 'GET') {
        return jsonResponse({
          success: true,
          message: 'Reports loaded',
          data: {
            content: [
              {
                id: 77,
                propertyId: 202,
                propertyTitle: 'Indiranagar Villa',
                propertyStatus: propStatus,
                reporterId: 9,
                reporterName: 'Aarav Tenant',
                reporterEmail: 'tenant@outbroker.in',
                reasonCategory: 'BROKER_IMPERSONATION',
                details: 'Caller demanded brokerage fee despite direct-owner badge.',
                status: reportStatus,
                resolutionNote: reportStatus === 'RESOLVED' ? 'Verified report and suspended listing.' : null,
                createdAt: '2026-12-02T09:15:00Z',
              },
            ],
            page: 0,
            size: 15,
            totalElements: 1,
            totalPages: 1,
          },
        });
      }
      if (url.endsWith('/admin/reports/77/resolve') && method === 'PATCH') {
        reportStatus = 'RESOLVED';
        return jsonResponse({
          success: true,
          message: 'Report resolved',
          data: {
            id: 77,
            propertyId: 202,
            propertyTitle: 'Indiranagar Villa',
            propertyStatus: 'SUSPENDED',
            reporterId: 9,
            reporterName: 'Aarav Tenant',
            reporterEmail: 'tenant@outbroker.in',
            reasonCategory: 'BROKER_IMPERSONATION',
            details: 'Caller demanded brokerage fee despite direct-owner badge.',
            status: 'RESOLVED',
            resolutionNote: 'Verified report and suspended listing.',
            createdAt: '2026-12-02T09:15:00Z',
          },
        });
      }
      if (url.endsWith('/admin/analytics')) {
        return jsonResponse({
          success: true,
          message: 'Analytics loaded',
          data: {
            totalActiveListings: 5,
            pendingApproval: 1,
            underReview: 0,
            approvedListings: 3,
            rejectedListings: 1,
            changesRequestedListings: 0,
            suspendedListings: 0,
            deletedListings: 1,
            approvalRatePercent: 75.0,
            openReports: 1,
            resolvedReports: 4,
            totalUsers: 6,
            activeUsers: 5,
            suspendedUsers: 1,
            usersByRole: { TENANT: 1, BUYER: 1, OWNER: 1, SELLER: 1, BROKER: 1, ADMIN: 1 },
            listingsByCity: { Bengaluru: 4, Mumbai: 1 },
            listingsByPurpose: { RENT: 3, SALE: 2 },
            listingsByType: { APARTMENT: 3, VILLA: 2 },
            gpsVerificationsByResult: { VERIFIED: 4, REJECTED_OUTSIDE_GEOFENCE: 1 },
          },
        });
      }
      if (url.includes('/admin/activity-logs')) {
        return jsonResponse({
          success: true,
          message: 'Logs loaded',
          data: {
            content: [
              {
                id: 901,
                adminId: 1,
                adminEmail: 'admin@outbroker.in',
                actionType: 'SOFT_DELETE_PROPERTY',
                targetType: 'PROPERTY',
                targetId: 202,
                summary: 'Soft-deleted duplicate listing while preserving audit trail.',
                createdAt: '2026-12-02T14:45:12Z',
              },
            ],
            page: 0,
            size: 20,
            totalElements: 1,
            totalPages: 1,
          },
        });
      }
      if (url.endsWith('/admin/settings') && method === 'GET') {
        return jsonResponse({
          success: true,
          message: 'Settings loaded',
          data: [
            {
              settingKey: 'default_geofence_radius_meters',
              settingValue: geofenceVal,
              description: 'Default on-site GPS geofence radius in meters.',
              valueType: 'INTEGER',
              updatedAt: '2026-12-01T00:00:00Z',
            },
          ],
        });
      }
      if (url.endsWith('/admin/settings/default_geofence_radius_meters') && method === 'PUT') {
        geofenceVal = '75';
        return jsonResponse({
          success: true,
          message: 'Updated',
          data: {
            settingKey: 'default_geofence_radius_meters',
            settingValue: '75',
            description: 'Default on-site GPS geofence radius in meters.',
            valueType: 'INTEGER',
            updatedAt: '2026-12-03T10:00:00Z',
          },
        });
      }
      if (url.endsWith('/admin/properties/202') && method === 'GET') {
        return jsonResponse({
          success: true,
          message: 'Detail loaded',
          data: {
            property: {
              id: 202,
              ownerId: 12,
              title: 'Indiranagar Villa',
              description: 'Spacious independent villa.',
              purpose: 'SALE',
              propertyType: 'VILLA',
              priceAmount: 25000000,
              depositAmount: 0,
              bhk: 4,
              bathrooms: 4,
              areaSqft: 3200,
              furnishing: 'FULLY_FURNISHED',
              city: 'Bengaluru',
              state: 'Karnataka',
              locality: 'Indiranagar',
              address: '100 Feet Road, Indiranagar',
              latitude: 12.9716,
              longitude: 77.6412,
              status: propStatus,
              verifiedBadge: false,
              locationVerified: true,
              rejectionReason: null,
              submittedAt: '2026-12-01T08:30:00Z',
              updatedAt: '2026-12-01T08:35:00Z',
              approvedAt: null,
              submissionCount: 1,
              version: 1,
              deletedAt: propDeletedAt,
              deletionReason: propDeletionReason,
            },
            amenities: ['Garden'],
            images: [],
            submitter: {
              id: 12,
              fullName: 'Priya Seller',
              email: 'seller@outbroker.in',
              phone: '+919876543211',
              role: 'SELLER',
              status: 'ACTIVE',
              city: 'Bengaluru',
              emailVerified: true,
              phoneVerified: true,
            },
            documents: [],
            approvalHistory: [],
            documentHistory: [],
            gpsLogs: [
              {
                id: 301,
                propertyId: 202,
                userId: 12,
                capturedLat: 12.97161,
                capturedLng: 77.64121,
                distanceMeters: 12.4,
                geofenceRadiusMeters: 50,
                accuracyMeters: 6.5,
                mockDetected: false,
                result: 'VERIFIED',
                reason: 'Within 50m geofence',
                createdAt: '2026-12-01T08:29:10Z',
              },
            ],
          },
        });
      }
      if (url.includes('/admin/properties/202') && method === 'DELETE') {
        propStatus = 'DELETED';
        propDeletedAt = '2026-12-03T11:11:11Z';
        propDeletionReason = 'Duplicate fraudulent listing removed while preserving audit trail.';
        return jsonResponse({
          success: true,
          message: 'Soft-deleted',
          data: {
            property: {
              id: 202,
              ownerId: 12,
              title: 'Indiranagar Villa',
              description: 'Spacious independent villa.',
              purpose: 'SALE',
              propertyType: 'VILLA',
              priceAmount: 25000000,
              depositAmount: 0,
              bhk: 4,
              bathrooms: 4,
              areaSqft: 3200,
              furnishing: 'FULLY_FURNISHED',
              city: 'Bengaluru',
              state: 'Karnataka',
              locality: 'Indiranagar',
              address: '100 Feet Road, Indiranagar',
              latitude: 12.9716,
              longitude: 77.6412,
              status: 'DELETED',
              verifiedBadge: false,
              locationVerified: true,
              rejectionReason: null,
              submittedAt: '2026-12-01T08:30:00Z',
              updatedAt: '2026-12-03T11:11:11Z',
              approvedAt: null,
              submissionCount: 1,
              version: 2,
              deletedAt: propDeletedAt,
              deletionReason: propDeletionReason,
            },
            amenities: ['Garden'],
            images: [],
            submitter: {
              id: 12,
              fullName: 'Priya Seller',
              email: 'seller@outbroker.in',
              phone: '+919876543211',
              role: 'SELLER',
              status: 'ACTIVE',
              city: 'Bengaluru',
              emailVerified: true,
              phoneVerified: true,
            },
            documents: [],
            approvalHistory: [],
            documentHistory: [],
            gpsLogs: [],
          },
        });
      }
      return jsonResponse({ success: false, message: 'Not found', data: null }, 404);
    });

    const user = userEvent.setup();
    render(<App />);

    // Sign in
    await screen.findByText('Administrator Sign In');
    await user.type(screen.getByLabelText('Administrator Email'), 'admin@outbroker.in');
    await user.type(screen.getByLabelText('Password'), 'InitialBootstrap#2026');
    await user.click(screen.getByTestId('admin-login-submit'));

    // 1. Initial password rotation alert banner renders on Dashboard Overview
    expect(await screen.findByTestId('must-change-password-banner')).toBeInTheDocument();

    // 2. Open Review Dossier -> verify GPS Telemetry & Exact UTC & Soft-Delete tombstoning
    await user.click(await screen.findByTestId('overview-review-btn-202'));
    expect(await screen.findByTestId('gps-verification-section')).toHaveTextContent('12.4m / 50m');
    expect(screen.getByTestId('property-submitted-utc')).toHaveTextContent('2026-12-01 08:30:00 UTC');
    await user.click(screen.getByTestId('action-soft-delete-property'));
    await user.type(
      screen.getByTestId('property-decision-note-input'),
      'Duplicate fraudulent listing removed while preserving audit trail.'
    );
    await user.click(screen.getByTestId('confirm-property-decision-btn'));
    expect(await screen.findByTestId('review-action-success')).toHaveTextContent(/immutably preserved/i);

    // 3. Users module: verify 6 canonical roles, admin protection badge, and suspend non-admin user
    await user.click(screen.getByTestId('nav-users'));
    expect(await screen.findByTestId('user-management-page')).toBeInTheDocument();
    const roleSelect = screen.getByTestId('users-role-filter');
    expect(roleSelect).toHaveTextContent('Seller');
    expect(roleSelect).toHaveTextContent('Broker');
    expect(await screen.findByTestId('admin-protected-badge-1')).toBeInTheDocument();
    await user.click(screen.getByTestId('suspend-user-btn-12'));
    await user.type(screen.getByTestId('user-status-reason-input'), 'Confirmed fake broker solicitation.');
    await user.click(screen.getByTestId('confirm-user-status-btn'));
    expect(await screen.findByTestId('users-status-notice')).toHaveTextContent(/SUSPENDED/i);

    // 4. Reported Properties module: resolve report & suspend listing checkbox
    await user.click(screen.getByTestId('nav-reported_properties'));
    expect(await screen.findByTestId('reported-properties-page')).toBeInTheDocument();
    await user.click(await screen.findByTestId('resolve-report-btn-77'));
    await user.type(screen.getByTestId('report-resolution-note-input'), 'Verified report and suspended listing.');
    await user.click(screen.getByTestId('report-suspend-listing-checkbox'));
    await user.click(screen.getByTestId('confirm-report-resolution-btn'));
    expect(await screen.findByTestId('reports-notice')).toHaveTextContent(/RESOLVED/i);

    // 5. Analytics module: live SQL aggregations
    await user.click(screen.getByTestId('nav-analytics'));
    expect(await screen.findByTestId('analytics-page')).toBeInTheDocument();
    expect(await screen.findByTestId('analytics-approval-rate')).toHaveTextContent('75.0%');

    // 6. Activity Logs module: append-only immutable UTC trail
    await user.click(screen.getByTestId('nav-activity_logs'));
    expect(await screen.findByTestId('activity-logs-page')).toBeInTheDocument();
    expect(await screen.findByText('2026-12-02 14:45:12 UTC')).toBeInTheDocument();

    // 7. Settings module: update DB setting & rotate initial admin password
    await user.click(screen.getByTestId('nav-settings'));
    expect(await screen.findByTestId('settings-page')).toBeInTheDocument();
    expect(screen.getByTestId('settings-rotation-required-badge')).toBeInTheDocument();
    const geoInput = await screen.findByTestId('setting-input-default_geofence_radius_meters');
    await user.clear(geoInput);
    await user.type(geoInput, '75');
    await user.click(screen.getByTestId('setting-save-default_geofence_radius_meters'));
    expect(await screen.findByTestId('setting-save-notice')).toHaveTextContent('= 75');

    await user.type(screen.getByTestId('current-password-input'), 'InitialBootstrap#2026');
    await user.type(screen.getByTestId('new-password-input'), 'RotatedStrongAdmin#2026');
    await user.type(screen.getByTestId('confirm-password-input'), 'RotatedStrongAdmin#2026');
    await user.click(screen.getByTestId('rotate-password-submit-btn'));
    expect(await screen.findByTestId('password-rotation-success')).toHaveTextContent(/rotated successfully/i);

    // Returning to Dashboard confirms must-change-password banner is cleared
    await user.click(screen.getByTestId('nav-dashboard'));
    await waitFor(() => {
      expect(screen.queryByTestId('must-change-password-banner')).not.toBeInTheDocument();
    });
  });
});
