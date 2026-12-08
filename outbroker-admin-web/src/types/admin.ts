export interface ApiEnvelope<T> {
  success: boolean;
  message: string;
  data: T | null;
  errors?: Record<string, string> | null;
  timestamp?: string;
}

export interface HealthPayload {
  status: string;
  service: string;
  version?: string;
  serverTime?: string;
}

export interface SetupStatusResponse {
  setupRequired: boolean;
  envManaged: boolean;
  message: string;
}

export interface AdminProfile {
  id: number;
  fullName: string;
  email: string;
  phone: string;
  role: string;
  status: string;
  city: string;
  mustChangePassword?: boolean;
  createdAt?: string;
  permissionVersion?: number;
  effectivePermissions?: EffectiveModulePermission[];
}

export interface ChangeAdminPasswordPayload {
  currentPassword: string;
  newPassword: string;
}

export interface AdminSessionResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  audience: string;
  admin: AdminProfile;
}

export interface AdminLoginPayload {
  email: string;
  password: string;
}

export interface InitialAdminSetupPayload {
  fullName: string;
  email: string;
  phone: string;
  password: string;
  setupSecret?: string;
}

export type AdminSectionId =
  | 'dashboard'
  | 'users'
  | 'moderators'
  | 'permission_requests'
  | 'my_permission_requests'
  | 'properties'
  | 'approval_verification'
  | 'live_verifications'
  | 'pending_properties'
  | 'approved_properties'
  | 'rejected_properties'
  | 'reported_properties'
  | 'analytics'
  | 'activity_logs'
  | 'settings';

export type CanonicalUserRole =
  | 'TENANT'
  | 'BUYER'
  | 'OWNER'
  | 'SELLER'
  | 'BROKER'
  | 'MODERATOR'
  | 'ADMIN';

export type PermissionModuleKey =
  | 'VERIFICATION_REVIEW'
  | 'PROPERTY_LISTINGS'
  | 'REPORTED_PROPERTIES'
  | 'ANALYTICS'
  | 'ACTIVITY_LOGS'
  | 'USER_MANAGEMENT'
  | 'MODERATOR_MANAGEMENT'
  | 'SYSTEM_SETTINGS';

export type PermissionOperation =
  | 'READ'
  | 'WRITE'
  | 'CREATE'
  | 'EDIT'
  | 'MODIFY'
  | 'DELETE';

export type ApprovalStatusFilter =
  | 'ALL'
  | 'PENDING_APPROVAL'
  | 'UNDER_REVIEW'
  | 'APPROVED'
  | 'REJECTED'
  | 'CHANGES_REQUESTED'
  | 'SUSPENDED'
  | 'DELETED';

export interface ApprovalQueueItem {
  propertyId: number;
  title: string;
  submittedByName: string;
  submitterId: number;
  submitterRole: string;
  propertyType: string;
  purpose: string;
  priceAmount: number;
  locality: string;
  city: string;
  state: string;
  submittedAt: string;
  updatedAt: string;
  resubmittedAt?: string | null;
  submissionCount: number;
  documentCount: number;
  verifiedDocumentCount: number;
  pendingDocumentCount: number;
  rejectedDocumentCount: number;
  documentSummaryStatus: string;
  imageCount: number;
  status: string;
  assignedAdminId?: number | null;
  assignedAdminName?: string | null;
  version: number;
}

export interface AdminDashboardSummary {
  totalProperties: number;
  pendingApproval: number;
  underReview: number;
  approvedProperties: number;
  rejectedProperties: number;
  changesRequested: number;
  documentsPendingVerification: number;
  totalUsers: number;
  recentPending: ApprovalQueueItem[];
}

export interface PagedResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface PropertySummary {
  id: number;
  ownerId: number;
  title: string;
  description: string;
  purpose: string;
  propertyType: string;
  priceAmount: number;
  depositAmount: number;
  bhk: number;
  bathrooms: number;
  areaSqft: number;
  furnishing: string;
  city: string;
  state: string;
  locality: string;
  address: string;
  latitude: number;
  longitude: number;
  status: string;
  verifiedBadge: boolean;
  locationVerified: boolean;
  rejectionReason?: string | null;
  submittedAt: string;
  updatedAt: string;
  approvedAt?: string | null;
  submissionCount: number;
  version: number;
  clientSubmissionId?: string | null;
  deletedAt?: string | null;
  deletionReason?: string | null;
}

export interface SubmitterInfo {
  id: number;
  fullName: string;
  email: string;
  phone: string;
  role: string;
  status: string;
  city: string;
  emailVerified: boolean;
  phoneVerified: boolean;
}

export interface PropertyImageItem {
  id: number;
  imageUrl: string;
  cover: boolean;
  sortOrder: number;
  verificationStatus: string;
  createdAt: string;
}

export interface PropertyDocumentItem {
  id: number;
  propertyId: number;
  documentType: string;
  fileName: string;
  mimeType: string;
  fileSizeBytes: number;
  uploaderId: number;
  uploadedByName: string;
  uploadedAt: string;
  verificationStatus: string;
  verifiedByAdminId?: number | null;
  verifiedByName?: string | null;
  verifiedAt?: string | null;
  rejectionReason?: string | null;
  adminNote?: string | null;
}

export interface ApprovalHistoryEntry {
  id: number;
  propertyId: number;
  adminId?: number | null;
  adminEmail?: string | null;
  actionType: string;
  previousStatus: string;
  newStatus: string;
  decisionNote: string;
  createdAt: string;
}

export interface DocumentVerificationHistoryEntry {
  id: number;
  documentId: number;
  adminId: number;
  adminEmail: string;
  previousStatus: string;
  newStatus: string;
  reason?: string | null;
  remarks?: string | null;
  createdAt: string;
}

export interface GpsLogEntry {
  id: number;
  propertyId: number;
  userId: number;
  capturedLat?: number | null;
  capturedLng?: number | null;
  distanceMeters?: number | null;
  geofenceRadiusMeters: number;
  accuracyMeters?: number | null;
  mockDetected: boolean;
  result: string;
  reason: string;
  createdAt: string;
}

export interface PropertyReviewDetail {
  property: PropertySummary;
  amenities: string[];
  images: PropertyImageItem[];
  submitter: SubmitterInfo;
  assignedAdminId?: number | null;
  assignedAdminName?: string | null;
  reviewStartedAt?: string | null;
  reviewedAt?: string | null;
  rejectedAt?: string | null;
  changesRequestedAt?: string | null;
  resubmittedAt?: string | null;
  documents: PropertyDocumentItem[];
  approvalHistory: ApprovalHistoryEntry[];
  documentHistory: DocumentVerificationHistoryEntry[];
  gpsLogs?: GpsLogEntry[];
}

export interface SignedDocumentAccess {
  documentId: number;
  fileName: string;
  mimeType: string;
  accessUrl: string;
  expiresAt: string;
}

export interface ApprovalQueueQuery {
  search?: string;
  status?: ApprovalStatusFilter;
  propertyType?: string;
  documentStatus?: string;
  minWaitingHours?: number;
  sort?: 'oldest' | 'newest' | 'longest_waiting' | 'recently_updated';
  page?: number;
  size?: number;
}

export interface AdminUserRow {
  id: number;
  fullName: string;
  email: string;
  phone: string;
  role: CanonicalUserRole | string;
  status: string;
  city: string;
  emailVerified: boolean;
  phoneVerified: boolean;
  mustChangePassword: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface PropertyReportRow {
  id: number;
  propertyId: number;
  propertyTitle: string;
  propertyStatus: string;
  reporterId: number;
  reporterName: string;
  reporterEmail: string;
  reasonCategory: string;
  details: string;
  status: string;
  resolvedByAdminId?: number | null;
  resolutionNote?: string | null;
  createdAt: string;
}

export interface AdminAnalyticsData {
  totalActiveListings: number;
  pendingApproval: number;
  underReview: number;
  approvedListings: number;
  rejectedListings: number;
  changesRequestedListings: number;
  suspendedListings: number;
  deletedListings: number;
  approvalRatePercent: number;
  openReports: number;
  resolvedReports: number;
  totalUsers: number;
  activeUsers: number;
  suspendedUsers: number;
  usersByRole: Record<string, number>;
  listingsByCity: Record<string, number>;
  listingsByPurpose: Record<string, number>;
  listingsByType: Record<string, number>;
  gpsVerificationsByResult: Record<string, number>;
}

export interface AdminActivityLogRow {
  id: number;
  adminId: number;
  adminEmail: string;
  actionType: string;
  targetType: string;
  targetId?: number | null;
  summary: string;
  createdAt: string;
}

export interface SystemSettingItem {
  settingKey: string;
  settingValue: string;
  description: string;
  valueType: 'INTEGER' | 'BOOLEAN' | 'TEXT' | string;
  updatedAt: string;
}

export type VerificationStatusFilter =
  | 'ALL'
  | 'PENDING_ADMIN_REVIEW'
  | 'APPROVED'
  | 'REJECTED';

export interface VerificationAuditEntry {
  id: number;
  submissionId?: number | null;
  propertyId: number;
  actorUserId?: number | null;
  actorRole: string;
  action: string;
  details: string;
  createdAt: string;
}

export interface AdminVerificationSubmission {
  id: number;
  propertyId: number;
  propertyTitle: string;
  propertyAddress: string;
  city: string;
  locality: string;
  registeredLat: number;
  registeredLng: number;
  geofenceRadiusMeters: number;
  maxAccuracyMeters: number;
  userId: number;
  submitterName: string;
  submitterEmail: string;
  capturedLat: number;
  capturedLng: number;
  accuracyMeters: number;
  distanceMeters: number;
  sha256: string;
  nonce: string;
  capturedAt: string;
  receivedAt: string;
  status: 'PENDING_ADMIN_REVIEW' | 'APPROVED' | 'REJECTED' | string;
  reviewedBy?: number | null;
  reviewedByEmail?: string | null;
  reviewedAt?: string | null;
  rejectionReason?: string | null;
  photoStreamPath: string;
  auditHistory: VerificationAuditEntry[];
}

export interface PermissionModuleItem {
  moduleKey: PermissionModuleKey | string;
  displayName: string;
  description: string;
  allowModeratorGrant: boolean;
  supportsRead: boolean;
  supportsWrite: boolean;
  supportsCreate: boolean;
  supportsEdit: boolean;
  supportsModify: boolean;
  supportsDelete: boolean;
  approvalRestrictedToAdmin: boolean;
}

export interface EffectiveModulePermission {
  moduleKey: PermissionModuleKey | string;
  displayName: string;
  canRead: boolean;
  canWrite: boolean;
  canCreate: boolean;
  canEdit: boolean;
  canModify: boolean;
  canDelete: boolean;
  expiresAt?: string | null;
  grantedAt?: string | null;
  grantReason?: string | null;
}

export interface ModeratorSummary {
  id: number;
  fullName: string;
  email: string;
  phone: string;
  role: string;
  status: string;
  city: string;
  permissionVersion: number;
  mustChangePassword: boolean;
  createdAt: string;
  updatedAt: string;
  activeModuleCount: number;
  pendingRequestCount: number;
  permissions: EffectiveModulePermission[];
}

export interface ModeratorDetail {
  id: number;
  fullName: string;
  email: string;
  phone: string;
  role: string;
  status: string;
  city: string;
  permissionVersion: number;
  mustChangePassword: boolean;
  createdAt: string;
  updatedAt: string;
  permissions: EffectiveModulePermission[];
  recentRequests: PermissionRequestItem[];
  recentAuditLogs: PermissionAuditEntry[];
}

export interface PermissionRequestItem {
  id: number;
  moderatorId: number;
  moderatorName: string;
  moderatorEmail: string;
  moduleKey: PermissionModuleKey | string;
  moduleDisplayName: string;
  requestedOperation: PermissionOperation | string;
  approvedOperation?: PermissionOperation | string | null;
  reason: string;
  requestedDurationHours?: number | null;
  status: 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED' | 'EXPIRED' | 'REVOKED' | string;
  reviewedByAdminId?: number | null;
  reviewedByAdminEmail?: string | null;
  reviewedAt?: string | null;
  decisionReason?: string | null;
  expiresAt?: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface PermissionAuditEntry {
  id: number;
  moderatorId: number;
  moderatorEmail: string;
  actorUserId?: number | null;
  actorEmail?: string | null;
  actorRole: string;
  moduleKey?: string | null;
  actionType: string;
  beforeStateJson?: string | null;
  afterStateJson?: string | null;
  reason?: string | null;
  createdAt: string;
}

export interface MyEffectivePermissionsResponse {
  userId: number;
  role: string;
  permissionVersion: number;
  permissions: EffectiveModulePermission[];
  availableModules: PermissionModuleItem[];
}

export interface CreateModeratorPayload {
  fullName: string;
  email: string;
  phone: string;
  password: string;
  city?: string;
  initialReadModules?: string[];
  reason?: string;
}

export interface UpdateModeratorPermissionPayload {
  canRead: boolean;
  canWrite: boolean;
  canCreate: boolean;
  canEdit: boolean;
  canModify: boolean;
  canDelete: boolean;
  durationHours?: number | null;
  reason?: string;
}

export interface SubmitPermissionRequestPayload {
  moduleKey: string;
  requestedOperation: PermissionOperation;
  reason: string;
  requestedDurationHours?: number | null;
}

export interface ApprovePermissionRequestPayload {
  grantedOperation?: PermissionOperation | null;
  durationHours?: number | null;
  decisionReason?: string;
}

