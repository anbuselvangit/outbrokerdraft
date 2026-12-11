import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AdminOperationGuardProvider } from '../context/AdminOperationGuardContext';
import { PropertyReviewPage } from '../pages/PropertyReviewPage';
import type { AdminVerificationSubmission, PropertyReviewDetail } from '../types/admin';

const mockUseAdminAuth = vi.fn();

vi.mock('../context/AdminAuthContext', () => ({
  useAdminAuth: () => mockUseAdminAuth(),
}));

function jsonResponse(payload: unknown, status = 200): Response {
  return new Response(JSON.stringify(payload), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function makeDetail(status: string, locationVerified: boolean): PropertyReviewDetail {
  return {
    property: {
      id: 404,
      ownerId: 12,
      title: 'Greenview 2BHK HSR Layout',
      description: 'Direct owner bright corner home with balcony.',
      purpose: 'RENT',
      propertyType: 'APARTMENT',
      priceAmount: 38000,
      depositAmount: 150000,
      bhk: 2,
      bathrooms: 2,
      areaSqft: 1180,
      furnishing: 'SEMI_FURNISHED',
      city: 'Bengaluru',
      state: 'Karnataka',
      locality: 'HSR Layout',
      address: 'Sector 2, HSR Layout',
      latitude: 12.9121,
      longitude: 77.6446,
      status,
      verifiedBadge: status === 'APPROVED',
      locationVerified,
      rejectionReason: null,
      submittedAt: '2026-12-10T08:00:00Z',
      updatedAt: '2026-12-10T08:05:00Z',
      approvedAt: status === 'APPROVED' ? '2026-12-10T08:30:00Z' : null,
      submissionCount: 1,
      version: 1,
    },
    amenities: ['Covered Parking', 'Lift'],
    images: [
      {
        id: 701,
        imageUrl: '/api/v1/properties/404/images/701/content',
        cover: true,
        sortOrder: 0,
        verificationStatus: 'UNVERIFIED',
        createdAt: '2026-12-10T08:01:00Z',
      },
      {
        id: 702,
        imageUrl: '/api/v1/properties/404/images/702/content',
        cover: false,
        sortOrder: 1,
        verificationStatus: 'UNVERIFIED',
        createdAt: '2026-12-10T08:02:00Z',
      },
    ],
    submitter: {
      id: 12,
      fullName: 'Dev Owner',
      email: 'dev.owner@test.local',
      phone: '+919912345678',
      role: 'OWNER',
      status: 'ACTIVE',
      city: 'Bengaluru',
      emailVerified: true,
      phoneVerified: false,
    },
    assignedAdminId: null,
    assignedAdminName: null,
    reviewStartedAt: null,
    reviewedAt: null,
    rejectedAt: null,
    changesRequestedAt: null,
    resubmittedAt: null,
    documents: [],
    approvalHistory: [],
    documentHistory: [],
  };
}

function makeVerification(status: AdminVerificationSubmission['status']): AdminVerificationSubmission {
  return {
    id: 801,
    propertyId: 404,
    propertyTitle: 'Greenview 2BHK HSR Layout',
    propertyAddress: 'Sector 2, HSR Layout',
    city: 'Bengaluru',
    locality: 'HSR Layout',
    registeredLat: 12.9121,
    registeredLng: 77.6446,
    geofenceRadiusMeters: 50,
    maxAccuracyMeters: 20,
    userId: 12,
    submitterName: 'Dev Owner',
    submitterEmail: 'dev.owner@test.local',
    capturedLat: 12.91215,
    capturedLng: 77.64462,
    accuracyMeters: 6.5,
    distanceMeters: 6.2,
    sha256: 'b'.repeat(64),
    nonce: 'nonce-hsr-12345',
    capturedAt: '2026-12-10T08:04:00Z',
    receivedAt: '2026-12-10T08:04:10Z',
    status,
    reviewedBy: status === 'APPROVED' ? 1 : null,
    reviewedByEmail: status === 'APPROVED' ? 'admin@outbroker.in' : null,
    reviewedAt: status === 'APPROVED' ? '2026-12-10T08:15:00Z' : null,
    rejectionReason: null,
    photoStreamPath: '/api/v1/admin/verifications/801/photo',
    auditHistory: [],
  };
}

describe('Admin Property Review Dossier — Authenticated House Photos & Independent Live Verification Approval', () => {
  const createdObjectUrls: string[] = [];
  const revokedObjectUrls: string[] = [];

  beforeEach(() => {
    createdObjectUrls.length = 0;
    revokedObjectUrls.length = 0;
    vi.restoreAllMocks();

    vi.stubGlobal('URL', {
      ...URL,
      createObjectURL: vi.fn(() => {
        const next = `blob:admin-test-${createdObjectUrls.length + 1}`;
        createdObjectUrls.push(next);
        return next;
      }),
      revokeObjectURL: vi.fn((url: string) => {
        revokedObjectUrls.push(url);
      }),
    });

    mockUseAdminAuth.mockReturnValue({
      accessToken: 'admin-jwt-secret-token',
      admin: {
        id: 1,
        fullName: 'Chief Admin',
        email: 'admin@outbroker.in',
        role: 'ADMIN',
      },
      isAdmin: true,
      isModerator: false,
      hasPermission: () => true,
    });
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('Test F & G: loads house photos & live CameraX proof via Bearer + no-store, keeps verification approval strictly independent from property approval, and revokes blob URLs on unmount', async () => {
    let propertyStatus = 'PENDING_APPROVAL';
    let locationVerified = false;
    let verificationStatus: AdminVerificationSubmission['status'] = 'PENDING_ADMIN_REVIEW';

    const housePhotoRequests: Array<{ url: string; auth: string | null; cache: RequestCache | undefined }> = [];
    let verificationApproveCalls = 0;
    let propertyApproveCalls = 0;

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      const method = (init?.method ?? 'GET').toUpperCase();
      const headers = new Headers(init?.headers);

      if (url.endsWith('/api/v1/admin/properties/404') && method === 'GET') {
        return jsonResponse({
          success: true,
          message: 'OK',
          data: makeDetail(propertyStatus, locationVerified),
        });
      }

      if (url.includes('/api/v1/admin/verifications?status=ALL') && method === 'GET') {
        return jsonResponse({
          success: true,
          message: 'OK',
          data: [makeVerification(verificationStatus)],
        });
      }

      if (url.includes('/api/v1/properties/404/images/') && url.endsWith('/content') && method === 'GET') {
        housePhotoRequests.push({
          url,
          auth: headers.get('Authorization'),
          cache: init?.cache,
        });
        return new Response(new Blob([new Uint8Array([0xff, 0xd8, 0xff, 0xd9])], { type: 'image/jpeg' }), {
          status: 200,
          headers: { 'Content-Type': 'image/jpeg', 'Cache-Control': 'no-store' },
        });
      }

      if (url.endsWith('/api/v1/admin/verifications/801/photo') && method === 'GET') {
        expect(headers.get('Authorization')).toBe('Bearer admin-jwt-secret-token');
        expect(init?.cache).toBe('no-store');
        return new Response(new Blob([new Uint8Array([0xff, 0xd8, 0xff, 0xd9])], { type: 'image/jpeg' }), {
          status: 200,
          headers: { 'Content-Type': 'image/jpeg', 'Cache-Control': 'no-store' },
        });
      }

      if (url.endsWith('/api/v1/admin/verifications/801/approve') && method === 'PATCH') {
        verificationApproveCalls++;
        verificationStatus = 'APPROVED';
        locationVerified = true;
        // CRITICAL: Approving verification MUST NOT auto-approve propertyStatus!
        return jsonResponse({
          success: true,
          message: 'Verification approved',
          data: makeVerification('APPROVED'),
        });
      }

      if (url.endsWith('/api/v1/admin/properties/404/approve') && method === 'PATCH') {
        propertyApproveCalls++;
        propertyStatus = 'APPROVED';
        return jsonResponse({
          success: true,
          message: 'Property approved',
          data: makeDetail('APPROVED', locationVerified),
        });
      }

      return jsonResponse({ success: false, message: `Unhandled mock URL: ${method} ${url}` }, 404);
    });

    const user = userEvent.setup();
    const onActionCompleted = vi.fn();

    const { unmount } = render(
      <AdminOperationGuardProvider>
        <PropertyReviewPage
          propertyId={404}
          onBack={vi.fn()}
          onActionCompleted={onActionCompleted}
        />
      </AdminOperationGuardProvider>
    );

    // Both uploaded house photos load via authenticated Bearer fetch with cache: 'no-store'
    await waitFor(() => {
      expect(screen.getByTestId('house-photo-img-701')).toBeInTheDocument();
      expect(screen.getByTestId('house-photo-img-702')).toBeInTheDocument();
    });

    expect(housePhotoRequests).toHaveLength(2);
    housePhotoRequests.forEach((req) => {
      expect(req.auth).toBe('Bearer admin-jwt-secret-token');
      expect(req.cache).toBe('no-store');
    });

    // Live CameraX GPS verification proof also renders independently in the dossier
    await waitFor(() => {
      expect(screen.getByTestId('dossier-live-verification-img')).toBeInTheDocument();
    });
    expect(screen.getByTestId('dossier-verification-status-badge')).toHaveTextContent(
      'Verification: PENDING_ADMIN_REVIEW'
    );

    // Step 1 (Independent Verification Approval): approve live verification ONLY
    await user.click(screen.getByTestId('dossier-approve-verification-btn'));

    await waitFor(() => {
      expect(verificationApproveCalls).toBe(1);
      expect(screen.getByTestId('dossier-verification-status-badge')).toHaveTextContent(
        'Verification: APPROVED'
      );
    });
    // Property must STILL remain PENDING_APPROVAL until separately approved
    expect(propertyApproveCalls).toBe(0);
    expect(propertyStatus).toBe('PENDING_APPROVAL');

    // Unmount cleans up all created blob URLs
    unmount();
    expect(revokedObjectUrls.length).toBeGreaterThanOrEqual(3);
  });
});
