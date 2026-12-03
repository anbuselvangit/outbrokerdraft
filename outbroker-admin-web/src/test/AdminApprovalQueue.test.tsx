import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import App from '../App';
import type { PropertyReviewDetail } from '../types/admin';

function jsonResponse(payload: unknown, status = 200): Response {
  return new Response(JSON.stringify(payload), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function makeReviewDetail(overrides: Partial<PropertyReviewDetail['property']> = {}): PropertyReviewDetail {
  return {
    property: {
      id: 101,
      ownerId: 42,
      title: 'Skyline 3BHK Koramangala',
      description: 'Direct owner corner apartment with covered parking.',
      purpose: 'RENT',
      propertyType: 'APARTMENT',
      priceAmount: 55000,
      depositAmount: 200000,
      bhk: 3,
      bathrooms: 3,
      areaSqft: 1680,
      furnishing: 'SEMI_FURNISHED',
      city: 'Bengaluru',
      state: 'Karnataka',
      locality: 'Koramangala',
      address: '80 Feet Road, Koramangala 4th Block',
      latitude: 12.9352,
      longitude: 77.6245,
      status: 'PENDING_APPROVAL',
      verifiedBadge: false,
      locationVerified: true,
      rejectionReason: null,
      submittedAt: '2026-11-30T10:00:00Z',
      updatedAt: '2026-11-30T10:15:00Z',
      approvedAt: null,
      submissionCount: 1,
      version: 3,
      ...overrides,
    },
    amenities: ['Lift', 'Power Backup', 'Security'],
    images: [],
    submitter: {
      id: 42,
      fullName: 'Rohan Sharma',
      email: 'rohan@outbroker.in',
      phone: '+91 9876543210',
      role: 'OWNER',
      status: 'ACTIVE',
      city: 'Bengaluru',
      emailVerified: true,
      phoneVerified: true,
    },
    assignedAdminId: null,
    assignedAdminName: null,
    reviewStartedAt: null,
    reviewedAt: null,
    rejectedAt: null,
    changesRequestedAt: null,
    resubmittedAt: null,
    documents: [
      {
        id: 501,
        propertyId: 101,
        documentType: 'OWNERSHIP_DEED',
        fileName: 'koramangala_sale_deed.pdf',
        mimeType: 'application/pdf',
        fileSizeBytes: 524288,
        uploaderId: 42,
        uploadedByName: 'Rohan Sharma',
        uploadedAt: '2026-11-30T10:05:00Z',
        verificationStatus: 'PENDING_VERIFICATION',
        verifiedByAdminId: null,
        verifiedByName: null,
        verifiedAt: null,
        rejectionReason: null,
        adminNote: null,
      },
    ],
    approvalHistory: [
      {
        id: 9001,
        propertyId: 101,
        adminId: null,
        adminEmail: null,
        actionType: 'SUBMITTED',
        previousStatus: 'DRAFT',
        newStatus: 'PENDING_APPROVAL',
        decisionNote: 'Owner submitted property for approval.',
        createdAt: '2026-11-30T10:00:00Z',
      },
    ],
    documentHistory: [],
  };
}

describe('OUTBROKER Admin Web Dashboard — KPIs, Approval Queue & Review Dossier', () => {
  beforeEach(() => {
    localStorage.clear();
    sessionStorage.clear();
    vi.restoreAllMocks();
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('loads 7 live KPI cards, navigates filtered 15-column queue, inspects dossier, verifies document, and approves property', async () => {
    let currentDetail = makeReviewDetail();
    let approvedCount = 5;
    let pendingCount = 2;
    const requestedUrls: string[] = [];

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      requestedUrls.push(url);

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
            },
          },
        });
      }
      if (url.endsWith('/admin/dashboard/summary')) {
        return jsonResponse({
          success: true,
          message: 'Summary loaded',
          data: {
            totalProperties: 10,
            pendingApproval: pendingCount,
            underReview: 1,
            approvedProperties: approvedCount,
            rejectedProperties: 1,
            changesRequested: 1,
            documentsPendingVerification: 3,
            totalUsers: 45,
            recentPending: [
              {
                propertyId: 101,
                title: 'Skyline 3BHK Koramangala',
                submittedByName: 'Rohan Sharma',
                submitterId: 42,
                submitterRole: 'OWNER',
                propertyType: 'APARTMENT',
                purpose: 'RENT',
                priceAmount: 55000,
                locality: 'Koramangala',
                city: 'Bengaluru',
                state: 'Karnataka',
                submittedAt: '2026-11-30T10:00:00Z',
                updatedAt: '2026-11-30T10:15:00Z',
                submissionCount: 1,
                documentCount: 1,
                verifiedDocumentCount: 0,
                pendingDocumentCount: 1,
                rejectedDocumentCount: 0,
                documentSummaryStatus: 'PENDING_VERIFICATION',
                imageCount: 4,
                status: 'PENDING_APPROVAL',
                assignedAdminId: null,
                assignedAdminName: null,
                version: 3,
              },
            ],
          },
        });
      }
      if (url.includes('/admin/properties?')) {
        return jsonResponse({
          success: true,
          message: 'Queue loaded',
          data: {
            content: [
              {
                propertyId: 101,
                title: 'Skyline 3BHK Koramangala',
                submittedByName: 'Rohan Sharma',
                submitterId: 42,
                submitterRole: 'OWNER',
                propertyType: 'APARTMENT',
                purpose: 'RENT',
                priceAmount: 55000,
                locality: 'Koramangala',
                city: 'Bengaluru',
                state: 'Karnataka',
                submittedAt: '2026-11-30T10:00:00Z',
                updatedAt: '2026-11-30T10:15:00Z',
                submissionCount: 1,
                documentCount: 1,
                verifiedDocumentCount: 0,
                pendingDocumentCount: 1,
                rejectedDocumentCount: 0,
                documentSummaryStatus: 'PENDING_VERIFICATION',
                imageCount: 4,
                status: currentDetail.property.status,
                assignedAdminId: currentDetail.assignedAdminId,
                assignedAdminName: currentDetail.assignedAdminName,
                version: currentDetail.property.version,
              },
            ],
            page: 0,
            size: 10,
            totalElements: 1,
            totalPages: 1,
          },
        });
      }
      if (url.endsWith('/admin/properties/101') && (!init?.method || init.method === 'GET')) {
        return jsonResponse({ success: true, message: 'Detail loaded', data: currentDetail });
      }
      if (url.endsWith('/admin/documents/501/access')) {
        return jsonResponse({
          success: true,
          message: 'Signed URL generated',
          data: {
            documentId: 501,
            fileName: 'koramangala_sale_deed.pdf',
            mimeType: 'application/pdf',
            accessUrl: 'https://storage.outbroker.in/signed/doc-501?exp=9999999',
            expiresAt: '2026-12-03T14:00:00Z',
          },
        });
      }
      if (url.endsWith('/admin/documents/501/verify')) {
        currentDetail = {
          ...currentDetail,
          documents: [
            {
              ...currentDetail.documents[0],
              verificationStatus: 'VERIFIED',
              verifiedByAdminId: 1,
              verifiedByName: 'Chief Admin',
              verifiedAt: '2026-12-03T13:30:00Z',
            },
          ],
        };
        return jsonResponse({ success: true, message: 'Verified', data: currentDetail.documents[0] });
      }
      if (url.endsWith('/admin/properties/101/start-review')) {
        currentDetail = {
          ...currentDetail,
          property: { ...currentDetail.property, status: 'UNDER_REVIEW', version: 4 },
          assignedAdminId: 1,
          assignedAdminName: 'Chief Admin',
        };
        return jsonResponse({ success: true, message: 'Review started', data: currentDetail });
      }
      if (url.endsWith('/admin/properties/101/approve')) {
        const body = JSON.parse(String(init?.body ?? '{}')) as { expectedVersion?: number };
        expect(body.expectedVersion).toBe(4);
        approvedCount = 6;
        pendingCount = 1;
        currentDetail = {
          ...currentDetail,
          property: {
            ...currentDetail.property,
            status: 'APPROVED',
            verifiedBadge: true,
            approvedAt: '2026-12-03T13:35:00Z',
            version: 5,
          },
        };
        return jsonResponse({ success: true, message: 'Property approved', data: currentDetail });
      }
      return jsonResponse({ success: false, message: 'Not found', data: null }, 404);
    });

    const user = userEvent.setup();
    render(<App />);

    // Sign in
    await screen.findByText('Administrator Sign In');
    await user.type(screen.getByLabelText('Administrator Email'), 'admin@outbroker.in');
    await user.type(screen.getByLabelText('Password'), 'AdminSecret@2026');
    await user.click(screen.getByTestId('admin-login-submit'));

    // Verify all 7 live KPI cards render with backend counts
    expect(await screen.findByTestId('kpi-total-properties')).toHaveTextContent('10');
    expect(screen.getByTestId('kpi-pending-approval')).toHaveTextContent('2');
    expect(screen.getByTestId('kpi-under-review')).toHaveTextContent('1');
    expect(screen.getByTestId('kpi-approved-properties')).toHaveTextContent('5');
    expect(screen.getByTestId('kpi-rejected-properties')).toHaveTextContent('1');
    expect(screen.getByTestId('kpi-changes-requested')).toHaveTextContent('1');
    expect(screen.getByTestId('kpi-docs-pending')).toHaveTextContent('3');

    // Click Pending Approval KPI card -> opens filtered 15-column Property Approval Queue
    await user.click(screen.getByTestId('kpi-pending-approval'));
    expect(await screen.findByTestId('property-approval-queue-table')).toBeInTheDocument();
    expect(screen.getByText('PROP-101')).toBeInTheDocument();
    expect(screen.getByText('Skyline 3BHK Koramangala')).toBeInTheDocument();

    // Open Property Review Dossier (Sections A-E)
    await user.click(screen.getByTestId('queue-review-btn-101'));
    expect(await screen.findByTestId('property-review-page')).toBeInTheDocument();
    expect(screen.getByText(/Section A • Property Information/i)).toBeInTheDocument();
    expect(screen.getByText(/Section B • Submitter Information/i)).toBeInTheDocument();
    expect(screen.getByText(/Section C • Submission Tracking/i)).toBeInTheDocument();
    expect(screen.getByText(/Section D • Private Ownership Document Verification/i)).toBeInTheDocument();
    expect(screen.getByText(/Section E • Approval & Verification Audit Trail/i)).toBeInTheDocument();

    // Signed document preview modal
    await user.click(screen.getByTestId('doc-view-btn-501'));
    const signedLink = await screen.findByTestId('signed-doc-open-link');
    expect(signedLink).toHaveAttribute('href', 'https://storage.outbroker.in/signed/doc-501?exp=9999999');
    await user.click(screen.getByText('Close'));

    // Verify document
    await user.click(screen.getByTestId('doc-verify-btn-501'));
    await user.click(screen.getByTestId('confirm-doc-decision-btn'));
    expect(await screen.findByTestId('review-action-success')).toHaveTextContent(/VERIFIED/i);

    // Start Review -> moves to UNDER_REVIEW
    await user.click(screen.getByTestId('action-start-review'));
    expect(await screen.findByTestId('review-action-success')).toHaveTextContent(/Under Review/i);

    // Approve property via confirmation modal
    await user.click(screen.getByTestId('action-approve-property'));
    await user.type(screen.getByTestId('property-decision-note-input'), 'Verified deed and GPS coordinates.');
    await user.click(screen.getByTestId('confirm-property-decision-btn'));
    expect(await screen.findByTestId('review-action-success')).toHaveTextContent(/approved and published/i);

    // Return to Dashboard -> KPI counts refresh live from backend (Approved 5 -> 6, Pending 2 -> 1)
    await user.click(screen.getByTestId('nav-dashboard'));
    await waitFor(() => {
      expect(screen.getByTestId('kpi-approved-properties')).toHaveTextContent('6');
      expect(screen.getByTestId('kpi-pending-approval')).toHaveTextContent('1');
    });
    expect(requestedUrls.some((u) => u.includes('/admin/properties?status=PENDING_APPROVAL'))).toBe(true);
  });

  it('enforces mandatory reason on Reject and displays 409 optimistic locking conflict banner', async () => {
    const detail = makeReviewDetail();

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
            },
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
            recentPending: [
              {
                propertyId: 101,
                title: 'Skyline 3BHK Koramangala',
                submittedByName: 'Rohan Sharma',
                submitterId: 42,
                submitterRole: 'OWNER',
                propertyType: 'APARTMENT',
                purpose: 'RENT',
                priceAmount: 55000,
                locality: 'Koramangala',
                city: 'Bengaluru',
                state: 'Karnataka',
                submittedAt: '2026-11-30T10:00:00Z',
                updatedAt: '2026-11-30T10:15:00Z',
                submissionCount: 1,
                documentCount: 1,
                verifiedDocumentCount: 0,
                pendingDocumentCount: 1,
                rejectedDocumentCount: 0,
                documentSummaryStatus: 'PENDING_VERIFICATION',
                imageCount: 0,
                status: 'PENDING_APPROVAL',
                version: 3,
              },
            ],
          },
        });
      }
      if (url.endsWith('/admin/properties/101')) {
        return jsonResponse({ success: true, message: 'OK', data: detail });
      }
      if (url.endsWith('/admin/properties/101/reject')) {
        return jsonResponse(
          { success: false, message: 'Conflict: Property was modified by another session.', data: null },
          409
        );
      }
      return jsonResponse({ success: false, message: 'Not found', data: null }, 404);
    });

    const user = userEvent.setup();
    render(<App />);

    await screen.findByText('Administrator Sign In');
    await user.type(screen.getByLabelText('Administrator Email'), 'admin@outbroker.in');
    await user.type(screen.getByLabelText('Password'), 'AdminSecret@2026');
    await user.click(screen.getByTestId('admin-login-submit'));

    // Open review directly from Dashboard Overview awaiting-approval table
    await user.click(await screen.findByTestId('overview-review-btn-101'));
    expect(await screen.findByTestId('property-review-page')).toBeInTheDocument();

    // Attempt reject without reason -> client validation blocks submit
    await user.click(screen.getByTestId('action-reject-property'));
    await user.click(screen.getByTestId('confirm-property-decision-btn'));
    expect(await screen.findByTestId('property-decision-modal-error')).toHaveTextContent(/minimum 5 characters/i);

    // Enter valid reason -> server returns 409 Conflict -> conflict banner with Refresh button appears
    await user.type(screen.getByTestId('property-decision-note-input'), 'Ownership deed name mismatch.');
    await user.click(screen.getByTestId('confirm-property-decision-btn'));
    expect(await screen.findByTestId('optimistic-lock-conflict-banner')).toHaveTextContent(/modified by another session/i);
    expect(screen.getByTestId('conflict-refresh-button')).toBeInTheDocument();
  });
});
