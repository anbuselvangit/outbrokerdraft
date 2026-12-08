import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AdminOperationGuardProvider } from '../context/AdminOperationGuardContext';
import { VerificationReviewPage } from '../pages/VerificationReviewPage';
import type { AdminVerificationSubmission } from '../types/admin';

const mockUseAdminAuth = vi.fn();

vi.mock('../context/AdminAuthContext', () => ({
  useAdminAuth: () => mockUseAdminAuth(),
}));

vi.mock('leaflet', () => {
  const noopChain = {
    addTo: vi.fn().mockReturnThis(),
    bindPopup: vi.fn().mockReturnThis(),
    bringToFront: vi.fn().mockReturnThis(),
    getBounds: vi.fn(() => ({ isValid: () => true })),
  };
  const mockL = {
    map: vi.fn(() => ({
      fitBounds: vi.fn(),
      remove: vi.fn(),
    })),
    tileLayer: vi.fn(() => noopChain),
    circle: vi.fn(() => noopChain),
    circleMarker: vi.fn(() => noopChain),
    polyline: vi.fn(() => noopChain),
    latLngBounds: vi.fn(() => ({
      extend: vi.fn(),
      isValid: () => true,
    })),
  };
  return { default: mockL, ...mockL };
});

function jsonResponse(payload: unknown, status = 200): Response {
  return new Response(JSON.stringify(payload), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

const SAMPLE_SUBMISSION: AdminVerificationSubmission = {
  id: 501,
  propertyId: 301,
  propertyTitle: 'Indiranagar Direct Owner 2BHK',
  propertyAddress: '100 Feet Road, Indiranagar',
  city: 'Bengaluru',
  locality: 'Indiranagar',
  registeredLat: 12.9716,
  registeredLng: 77.5946,
  geofenceRadiusMeters: 50,
  maxAccuracyMeters: 20,
  userId: 88,
  submitterName: 'Meera Owner',
  submitterEmail: 'meera@outbroker.in',
  capturedLat: 12.97171,
  capturedLng: 77.5946,
  accuracyMeters: 8.4,
  distanceMeters: 12.2,
  sha256: 'a'.repeat(64),
  nonce: 'nonce-single-use-1234',
  capturedAt: '2026-12-07T10:00:00Z',
  receivedAt: '2026-12-07T10:00:12Z',
  status: 'PENDING_ADMIN_REVIEW',
  reviewedBy: null,
  reviewedByEmail: null,
  reviewedAt: null,
  rejectionReason: null,
  photoStreamPath: '/api/v1/admin/verifications/501/photo',
  auditHistory: [
    {
      id: 901,
      submissionId: 501,
      propertyId: 301,
      actorUserId: 88,
      actorRole: 'OWNER',
      action: 'SUBMISSION_CREATED',
      details: 'Live CameraX photo and GPS fix accepted for admin review (distance 12.2m, accuracy ±8.4m).',
      createdAt: '2026-12-07T10:00:12Z',
    },
  ],
};

describe('Admin Web VerificationReviewPage — Private Photo Stream, Map, and Strict Single-ADMIN RBAC', () => {
  let fetchSpy: ReturnType<typeof vi.spyOn>;
  const createObjectUrlSpy = vi.fn(() => 'blob:http://localhost/private-photo-501');
  const revokeObjectUrlSpy = vi.fn();
  let originalCreateObjectURL: typeof URL.createObjectURL | undefined;
  let originalRevokeObjectURL: typeof URL.revokeObjectURL | undefined;

  beforeEach(() => {
    originalCreateObjectURL = URL.createObjectURL;
    originalRevokeObjectURL = URL.revokeObjectURL;
    URL.createObjectURL = createObjectUrlSpy;
    URL.revokeObjectURL = revokeObjectUrlSpy;
    createObjectUrlSpy.mockClear();
    revokeObjectUrlSpy.mockClear();
  });

  afterEach(() => {
    vi.restoreAllMocks();
    if (originalCreateObjectURL) {
      URL.createObjectURL = originalCreateObjectURL;
    }
    if (originalRevokeObjectURL) {
      URL.revokeObjectURL = originalRevokeObjectURL;
    }
  });

  it('streams private photo with Bearer auth & no-store, renders map/telemetry/audit, and allows ADMIN approval', async () => {
    const user = userEvent.setup();
    let currentSubmission = { ...SAMPLE_SUBMISSION };

    mockUseAdminAuth.mockReturnValue({
      accessToken: 'admin-jwt-token-xyz',
      isAdmin: true,
      isModerator: false,
      hasPermission: () => true,
      admin: {
        id: 1,
        fullName: 'Chief Admin',
        email: 'admin@outbroker.in',
        phone: '+919000000001',
        role: 'ADMIN',
        status: 'ACTIVE',
        city: 'Bengaluru',
      },
    });

    fetchSpy = vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = typeof input === 'string' ? input : input instanceof URL ? input.toString() : input.url;

      if (url.includes('/admin/verifications/501/photo')) {
        const headers = new Headers(init?.headers);
        expect(headers.get('Authorization')).toBe('Bearer admin-jwt-token-xyz');
        expect(init?.cache).toBe('no-store');
        return new Response(new Uint8Array([0xff, 0xd8, 0xff, 0xe0]), {
          status: 200,
          headers: {
            'Content-Type': 'image/jpeg',
            'Cache-Control': 'no-store',
          },
        });
      }

      if (url.includes('/admin/verifications/501/approve') && init?.method === 'PATCH') {
        currentSubmission = {
          ...currentSubmission,
          status: 'APPROVED',
          reviewedBy: 1,
          reviewedByEmail: 'admin@outbroker.in',
          reviewedAt: '2026-12-07T10:05:00Z',
        };
        return jsonResponse({ success: true, message: 'Approved', data: currentSubmission });
      }

      if (url.includes('/admin/verifications/501')) {
        return jsonResponse({ success: true, message: 'Detail', data: currentSubmission });
      }

      if (url.includes('/admin/verifications')) {
        return jsonResponse({ success: true, message: 'List', data: [currentSubmission] });
      }

      return jsonResponse({ success: false, message: 'Not Found', data: null }, 404);
    });

    const onActionCompleted = vi.fn();
    render(
      <AdminOperationGuardProvider>
        <VerificationReviewPage onActionCompleted={onActionCompleted} />
      </AdminOperationGuardProvider>
    );

    // Wait for list, detail, and private photo stream
    await waitFor(() => {
      expect(screen.getByTestId('private-verification-photo')).toHaveAttribute(
        'src',
        'blob:http://localhost/private-photo-501'
      );
    });

    expect(screen.getByTestId('metric-distance')).toHaveTextContent('12.2 m');
    expect(screen.getByTestId('metric-accuracy')).toHaveTextContent('±8.4 m');
    expect(screen.getByTestId('verification-geofence-map-card')).toBeInTheDocument();
    expect(screen.getByTestId('verification-audit-history')).toHaveTextContent('SUBMISSION CREATED');

    // Approve & Reject buttons must be visible for ADMIN
    const approveBtn = screen.getByTestId('approve-verification-button');
    const rejectBtn = screen.getByTestId('reject-verification-button');
    expect(approveBtn).toBeVisible();
    expect(rejectBtn).toBeVisible();

    await user.type(screen.getByTestId('verification-decision-note'), 'Exterior signage matches listing');
    await user.click(approveBtn);

    await waitFor(() => {
      expect(onActionCompleted).toHaveBeenCalledTimes(1);
    });
    expect(screen.getByText(/Verification #501 approved/i)).toBeInTheDocument();
    expect(fetchSpy).toHaveBeenCalled();
  });

  it('hides Approve and Reject buttons when the server returns any non-ADMIN role (strict single-ADMIN policy)', async () => {
    mockUseAdminAuth.mockReturnValue({
      accessToken: 'non-admin-token',
      isAdmin: false,
      isModerator: true,
      hasPermission: (mod: string, op: string) =>
        mod === 'VERIFICATION_REVIEW' && op === 'READ',
      admin: {
        id: 42,
        fullName: 'Read Only Reviewer',
        email: 'reviewer@outbroker.in',
        phone: '+919000000042',
        role: 'MODERATOR',
        status: 'ACTIVE',
        city: 'Bengaluru',
      },
    });

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = typeof input === 'string' ? input : input instanceof URL ? input.toString() : input.url;
      if (url.includes('/admin/verifications/501/photo')) {
        return new Response(new Uint8Array([0xff, 0xd8, 0xff]), {
          status: 200,
          headers: { 'Content-Type': 'image/jpeg' },
        });
      }
      if (url.includes('/admin/verifications/501')) {
        return jsonResponse({ success: true, message: 'Detail', data: SAMPLE_SUBMISSION });
      }
      return jsonResponse({ success: true, message: 'List', data: [SAMPLE_SUBMISSION] });
    });

    render(
      <AdminOperationGuardProvider>
        <VerificationReviewPage />
      </AdminOperationGuardProvider>
    );

    await waitFor(() => {
      expect(screen.getByTestId('verification-detail-status')).toHaveTextContent(
        'PENDING ADMIN REVIEW'
      );
    });

    // Strict RBAC UI requirement: Approve and Reject buttons MUST be hidden for non-ADMIN roles
    expect(screen.queryByTestId('approve-verification-button')).not.toBeInTheDocument();
    expect(screen.queryByTestId('reject-verification-button')).not.toBeInTheDocument();
    expect(screen.queryByTestId('admin-verification-decision-panel')).not.toBeInTheDocument();
    expect(screen.getByTestId('non-admin-readonly-notice')).toBeInTheDocument();
  });
});
