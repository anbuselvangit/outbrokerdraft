import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AdminLayout } from '../components/AdminLayout';
import { AdminOperationGuardProvider } from '../context/AdminOperationGuardContext';
import { ModeratorManagementPage } from '../pages/ModeratorManagementPage';
import { MyPermissionRequestsPage } from '../pages/MyPermissionRequestsPage';
import { PermissionRequestsPage } from '../pages/PermissionRequestsPage';
import type {
  ModeratorDetail,
  ModeratorSummary,
  PermissionModuleItem,
  PermissionRequestItem,
} from '../types/admin';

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

const MODULES: PermissionModuleItem[] = [
  {
    moduleKey: 'VERIFICATION_REVIEW',
    displayName: 'Verification Review',
    description: 'Inspect live camera captures and GPS telemetry',
    allowModeratorGrant: true,
    supportsRead: true,
    supportsWrite: false,
    supportsCreate: false,
    supportsEdit: false,
    supportsModify: false,
    supportsDelete: false,
    approvalRestrictedToAdmin: true,
  },
  {
    moduleKey: 'PROPERTY_LISTINGS',
    displayName: 'Property Listings',
    description: 'Inspect and manage non-approval property workflows',
    allowModeratorGrant: true,
    supportsRead: true,
    supportsWrite: true,
    supportsCreate: false,
    supportsEdit: true,
    supportsModify: true,
    supportsDelete: true,
    approvalRestrictedToAdmin: true,
  },
  {
    moduleKey: 'USER_MANAGEMENT',
    displayName: 'User Management',
    description: 'ADMIN-only user governance',
    allowModeratorGrant: false,
    supportsRead: false,
    supportsWrite: false,
    supportsCreate: false,
    supportsEdit: false,
    supportsModify: false,
    supportsDelete: false,
    approvalRestrictedToAdmin: true,
  },
];

const SAMPLE_MOD_SUMMARY: ModeratorSummary = {
  id: 42,
  fullName: 'Anita Moderator',
  email: 'anita.mod@outbroker.in',
  phone: '+919000000042',
  role: 'MODERATOR',
  status: 'ACTIVE',
  city: 'Bengaluru',
  permissionVersion: 1,
  mustChangePassword: false,
  createdAt: '2026-12-08T10:00:00Z',
  updatedAt: '2026-12-08T10:00:00Z',
  activeModuleCount: 1,
  pendingRequestCount: 1,
  permissions: [
    {
      moduleKey: 'VERIFICATION_REVIEW',
      displayName: 'Verification Review',
      canRead: true,
      canWrite: false,
      canCreate: false,
      canEdit: false,
      canModify: false,
      canDelete: false,
      expiresAt: null,
    },
  ],
};

const SAMPLE_MOD_DETAIL: ModeratorDetail = {
  ...SAMPLE_MOD_SUMMARY,
  recentRequests: [],
  recentAuditLogs: [
    {
      id: 101,
      moderatorId: 42,
      moderatorEmail: 'anita.mod@outbroker.in',
      actorUserId: 1,
      actorEmail: 'admin@outbroker.in',
      actorRole: 'ADMIN',
      moduleKey: 'VERIFICATION_REVIEW',
      actionType: 'MODULE_ASSIGNED_READ_ONLY',
      reason: 'Initial read-only verification inspection access.',
      createdAt: '2026-12-08T10:00:00Z',
    },
  ],
};

const SAMPLE_REQUEST: PermissionRequestItem = {
  id: 77,
  moderatorId: 42,
  moderatorName: 'Anita Moderator',
  moderatorEmail: 'anita.mod@outbroker.in',
  moduleKey: 'PROPERTY_LISTINGS',
  moduleDisplayName: 'Property Listings',
  requestedOperation: 'MODIFY',
  approvedOperation: null,
  reason: 'Need temporary review assignment permission for weekend shift.',
  requestedDurationHours: 8,
  status: 'PENDING',
  createdAt: '2026-12-08T11:00:00Z',
  updatedAt: '2026-12-08T11:00:00Z',
};

describe('Admin Web Dynamic Moderator RBAC & Permission Request Workflows', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('filters AdminLayout navigation dynamically for MODERATOR showing only authorized modules and hiding ADMIN-only items', () => {
    mockUseAdminAuth.mockReturnValue({
      admin: {
        id: 42,
        fullName: 'Anita Moderator',
        email: 'anita.mod@outbroker.in',
        phone: '+919000000042',
        role: 'MODERATOR',
        status: 'ACTIVE',
        city: 'Bengaluru',
      },
      accessToken: 'mod-token',
      isAdmin: false,
      isModerator: true,
      hasPermission: (mod: string, op: string) =>
        mod === 'VERIFICATION_REVIEW' && op === 'READ',
      backendHealth: { status: 'UP', service: 'outbroker' },
      logout: vi.fn(),
    });

    render(
      <AdminOperationGuardProvider>
        <AdminLayout activeSection="live_verifications" onSelectSection={vi.fn()}>
          <div>Workspace</div>
        </AdminLayout>
      </AdminOperationGuardProvider>
    );

    expect(screen.getByTestId('sidebar-role-badge')).toHaveTextContent('MODERATOR');
    expect(screen.getByTestId('nav-live_verifications')).toBeInTheDocument();
    expect(screen.getByTestId('nav-my_permission_requests')).toBeInTheDocument();

    // Unauthorized and ADMIN-only modules MUST NOT be rendered for this moderator
    expect(screen.queryByTestId('nav-dashboard')).not.toBeInTheDocument();
    expect(screen.queryByTestId('nav-users')).not.toBeInTheDocument();
    expect(screen.queryByTestId('nav-moderators')).not.toBeInTheDocument();
    expect(screen.queryByTestId('nav-permission_requests')).not.toBeInTheDocument();
    expect(screen.queryByTestId('nav-settings')).not.toBeInTheDocument();
    expect(screen.queryByTestId('nav-reported_properties')).not.toBeInTheDocument();
  });

  it('allows ADMIN to view moderators, configure independent module flags, and approve moderator permission requests', async () => {
    const user = userEvent.setup();
    mockUseAdminAuth.mockReturnValue({
      accessToken: 'admin-token',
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

    let currentRequest = { ...SAMPLE_REQUEST };

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = typeof input === 'string' ? input : input instanceof URL ? input.toString() : input.url;
      if (url.includes('/admin/moderators/modules')) {
        return jsonResponse({ success: true, message: 'OK', data: MODULES });
      }
      if (url.includes('/admin/moderators/42')) {
        return jsonResponse({ success: true, message: 'OK', data: SAMPLE_MOD_DETAIL });
      }
      if (url.includes('/admin/moderators')) {
        return jsonResponse({ success: true, message: 'OK', data: [SAMPLE_MOD_SUMMARY] });
      }
      if (url.includes('/admin/permission-requests/77/approve') && init?.method === 'PATCH') {
        currentRequest = {
          ...currentRequest,
          status: 'APPROVED',
          approvedOperation: 'MODIFY',
          decisionReason: 'Approved for 8h shift',
        };
        return jsonResponse({ success: true, message: 'Approved', data: currentRequest });
      }
      if (url.includes('/admin/permission-requests')) {
        return jsonResponse({ success: true, message: 'OK', data: [currentRequest] });
      }
      return jsonResponse({ success: false, message: 'Not Found', data: null }, 404);
    });

    const { unmount } = render(
      <AdminOperationGuardProvider>
        <ModeratorManagementPage />
      </AdminOperationGuardProvider>
    );

    await waitFor(() => {
      expect(screen.getByTestId('moderator-row-42')).toBeInTheDocument();
      expect(screen.getByTestId('perm-row-VERIFICATION_REVIEW')).toBeInTheDocument();
      expect(screen.getByTestId('moderator-audit-logs')).toHaveTextContent('MODULE ASSIGNED READ ONLY');
    });

    unmount();

    render(
      <AdminOperationGuardProvider>
        <PermissionRequestsPage />
      </AdminOperationGuardProvider>
    );

    await waitFor(() => {
      expect(screen.getByTestId('perm-request-card-77')).toBeInTheDocument();
    });
    await user.click(screen.getByTestId('approve-perm-req-77'));
    await user.type(screen.getByTestId('review-req-decision-reason'), 'Approved for 8h shift');
    await user.click(screen.getByTestId('confirm-perm-req-decision-btn'));

    await waitFor(() => {
      expect(screen.getByTestId('perm-requests-notice')).toHaveTextContent(/Approved request #77/i);
    });
  });

  it('allows MODERATOR to submit an elevated permission request that remains PENDING with zero self-approve buttons', async () => {
    const user = userEvent.setup();
    const refreshPermissions = vi.fn().mockResolvedValue([]);

    mockUseAdminAuth.mockReturnValue({
      accessToken: 'mod-token',
      isAdmin: false,
      isModerator: true,
      refreshPermissions,
      hasPermission: (mod: string, op: string) =>
        mod === 'PROPERTY_LISTINGS' && op === 'READ',
      admin: {
        id: 42,
        fullName: 'Anita Moderator',
        email: 'anita.mod@outbroker.in',
        phone: '+919000000042',
        role: 'MODERATOR',
        status: 'ACTIVE',
        city: 'Bengaluru',
      },
    });

    let myRequests: PermissionRequestItem[] = [];

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = typeof input === 'string' ? input : input instanceof URL ? input.toString() : input.url;
      if (url.includes('/admin/permissions/my')) {
        return jsonResponse({
          success: true,
          message: 'OK',
          data: {
            userId: 42,
            role: 'MODERATOR',
            permissionVersion: 1,
            permissions: [
              {
                moduleKey: 'PROPERTY_LISTINGS',
                displayName: 'Property Listings',
                canRead: true,
                canWrite: false,
                canCreate: false,
                canEdit: false,
                canModify: false,
                canDelete: false,
              },
            ],
            availableModules: MODULES,
          },
        });
      }
      if (url.includes('/admin/permission-requests/mine')) {
        return jsonResponse({ success: true, message: 'OK', data: myRequests });
      }
      if (url.includes('/admin/permission-requests') && init?.method === 'POST') {
        myRequests = [SAMPLE_REQUEST];
        return jsonResponse({ success: true, message: 'Created', data: SAMPLE_REQUEST }, 201);
      }
      return jsonResponse({ success: false, message: 'Not Found', data: null }, 404);
    });

    render(<MyPermissionRequestsPage />);

    await waitFor(() => {
      expect(screen.getByTestId('my-effective-permissions')).toBeInTheDocument();
    });

    await user.type(
      screen.getByTestId('request-reason-input'),
      'Need temporary review assignment permission for weekend shift.'
    );
    await user.click(screen.getByTestId('submit-permission-request-btn'));

    await waitFor(() => {
      expect(screen.getByTestId('my-perm-notice')).toHaveTextContent(/Status is PENDING/i);
    });
    expect(screen.getByTestId('my-request-row-77')).toHaveTextContent('PENDING');
    expect(screen.queryByTestId('approve-perm-req-77')).not.toBeInTheDocument();
  });
});
