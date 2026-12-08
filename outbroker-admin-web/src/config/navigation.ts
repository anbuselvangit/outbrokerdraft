import type { AdminSectionId, PermissionModuleKey } from '../types/admin';

export interface AdminNavItem {
  id: AdminSectionId;
  label: string;
  group: 'Overview' | 'Property Verification' | 'Moderation & Users' | 'Governance';
  moduleNumber: number;
  summary: string;
  plannedEndpoints: string[];
  /** Module key required for MODERATOR READ visibility. Undefined means controlled by adminOnly/moderatorOnly. */
  requiredModule?: PermissionModuleKey;
  /** Strictly visible only to the designated ADMIN account. */
  adminOnly?: boolean;
  /** Visible only to MODERATOR accounts (self-service access request portal). */
  moderatorOnly?: boolean;
}

export const ADMIN_NAV_ITEMS: AdminNavItem[] = [
  {
    id: 'dashboard',
    label: 'Admin Dashboard',
    group: 'Overview',
    moduleNumber: 1,
    summary: 'Verified Admin session overview, Spring Boot API health diagnostics, and operational module status.',
    plannedEndpoints: ['GET /api/v1/health', 'GET /api/v1/admin/auth/me', 'GET /api/v1/admin/dashboard/summary'],
    adminOnly: true,
  },
  {
    id: 'my_permission_requests',
    label: 'My Permission Requests',
    group: 'Overview',
    moduleNumber: 1,
    summary: 'Inspect your active module permissions, temporary expiry timers, and submit elevated permission requests to the Administrator.',
    plannedEndpoints: [
      'GET /api/v1/admin/permissions/my',
      'GET /api/v1/admin/permission-requests/mine',
      'POST /api/v1/admin/permission-requests',
    ],
    moderatorOnly: true,
  },
  {
    id: 'approval_verification',
    label: 'Property Approval & Verification',
    group: 'Property Verification',
    moduleNumber: 2,
    summary: 'Full inspection workspace for live GPS verification logs, private ownership documents, and Approve/Reject/Request Changes actions.',
    plannedEndpoints: [
      'GET /api/v1/admin/properties/{id}',
      'PATCH /api/v1/admin/properties/{id}/approve',
      'PATCH /api/v1/admin/properties/{id}/reject',
      'PATCH /api/v1/admin/properties/{id}/request-changes',
      'PATCH /api/v1/admin/documents/{id}/verify',
    ],
    requiredModule: 'PROPERTY_LISTINGS',
  },
  {
    id: 'live_verifications',
    label: 'Verification Review',
    group: 'Property Verification',
    moduleNumber: 2,
    summary: 'Inspect private CameraX live photo captures, Leaflet geofence maps, GPS accuracy/distance telemetry, and approve or reject verification submissions.',
    plannedEndpoints: [
      'GET /api/v1/admin/verifications',
      'GET /api/v1/admin/verifications/{id}',
      'GET /api/v1/admin/verifications/{id}/photo',
      'PATCH /api/v1/admin/verifications/{id}/approve',
      'PATCH /api/v1/admin/verifications/{id}/reject',
    ],
    requiredModule: 'VERIFICATION_REVIEW',
  },
  {
    id: 'pending_properties',
    label: 'Pending Properties',
    group: 'Property Verification',
    moduleNumber: 2,
    summary: 'Mandatory approval queue listing every Owner submission in PENDING_APPROVAL or RESUBMITTED status.',
    plannedEndpoints: ['GET /api/v1/admin/properties?status=PENDING_APPROVAL'],
    requiredModule: 'PROPERTY_LISTINGS',
  },
  {
    id: 'approved_properties',
    label: 'Approved Properties',
    group: 'Property Verification',
    moduleNumber: 2,
    summary: 'Live customer-visible marketplace listings with verification badges, approval timestamps, and suspend actions.',
    plannedEndpoints: ['GET /api/v1/admin/properties?status=APPROVED'],
    requiredModule: 'PROPERTY_LISTINGS',
  },
  {
    id: 'rejected_properties',
    label: 'Rejected Properties',
    group: 'Property Verification',
    moduleNumber: 2,
    summary: 'Hidden rejected listings with mandatory rejection reasons, reviewer identity, and decision timestamps.',
    plannedEndpoints: ['GET /api/v1/admin/properties?status=REJECTED'],
    requiredModule: 'PROPERTY_LISTINGS',
  },
  {
    id: 'properties',
    label: 'Property Management',
    group: 'Property Verification',
    moduleNumber: 3,
    summary: 'Master inventory across all property statuses with multi-facet search, deactivation, and permanent deletion controls.',
    plannedEndpoints: ['GET /api/v1/admin/properties', 'DELETE /api/v1/admin/properties/{id}'],
    requiredModule: 'PROPERTY_LISTINGS',
  },
  {
    id: 'users',
    label: 'User Management',
    group: 'Moderation & Users',
    moduleNumber: 3,
    summary: 'Directory of Tenant, Buyer, Owner, and Admin accounts with status filtering and suspend/activate enforcement.',
    plannedEndpoints: ['GET /api/v1/admin/users', 'PATCH /api/v1/admin/users/{id}/status'],
    adminOnly: true,
  },
  {
    id: 'moderators',
    label: 'Moderator Management',
    group: 'Moderation & Users',
    moduleNumber: 3,
    summary: 'Provision independent MODERATOR accounts, assign READ-ONLY modules, grant granular temporary/permanent permissions, and audit every change.',
    plannedEndpoints: [
      'GET /api/v1/admin/moderators',
      'POST /api/v1/admin/moderators',
      'PUT /api/v1/admin/moderators/{id}/permissions/{moduleKey}',
    ],
    adminOnly: true,
  },
  {
    id: 'permission_requests',
    label: 'Permission Requests',
    group: 'Moderation & Users',
    moduleNumber: 3,
    summary: 'Review pending moderator requests for Write, Create, Edit, Modify, or Delete permissions with temporary or permanent approval controls.',
    plannedEndpoints: [
      'GET /api/v1/admin/permission-requests',
      'PATCH /api/v1/admin/permission-requests/{id}/approve',
      'PATCH /api/v1/admin/permission-requests/{id}/reject',
    ],
    adminOnly: true,
  },
  {
    id: 'reported_properties',
    label: 'Reported Properties',
    group: 'Moderation & Users',
    moduleNumber: 4,
    summary: 'User-flagged suspicious listings moderation queue with Resolve, Dismiss, and Suspend Listing actions.',
    plannedEndpoints: ['GET /api/v1/admin/reports', 'PATCH /api/v1/admin/reports/{id}/resolve'],
    requiredModule: 'REPORTED_PROPERTIES',
  },
  {
    id: 'analytics',
    label: 'Analytics',
    group: 'Governance',
    moduleNumber: 4,
    summary: 'Platform-wide marketplace metrics, city/purpose distributions, approval funnel velocity, and GPS pass/fail telemetry.',
    plannedEndpoints: ['GET /api/v1/admin/analytics'],
    requiredModule: 'ANALYTICS',
  },
  {
    id: 'activity_logs',
    label: 'Admin Activity Logs',
    group: 'Governance',
    moduleNumber: 5,
    summary: 'Immutable PostgreSQL audit trail capturing Admin logins, logouts, approvals, rejections, user suspensions, and config changes.',
    plannedEndpoints: ['GET /api/v1/admin/activity-logs'],
    requiredModule: 'ACTIVITY_LOGS',
  },
  {
    id: 'settings',
    label: 'Settings',
    group: 'Governance',
    moduleNumber: 5,
    summary: 'Platform compliance rules including default geofence radius, GPS accuracy ceiling, critical-edit re-approval, and listing expiry.',
    plannedEndpoints: ['GET /api/v1/admin/settings', 'PUT /api/v1/admin/settings/{key}'],
    adminOnly: true,
  },
];

export const NAV_GROUPS: Array<AdminNavItem['group']> = [
  'Overview',
  'Property Verification',
  'Moderation & Users',
  'Governance',
];
