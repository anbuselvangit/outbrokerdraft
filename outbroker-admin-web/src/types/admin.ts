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
  createdAt?: string;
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
  | 'properties'
  | 'approval_verification'
  | 'pending_properties'
  | 'approved_properties'
  | 'rejected_properties'
  | 'reported_properties'
  | 'analytics'
  | 'activity_logs'
  | 'settings';

export type ApprovalStatusFilter =
  | 'ALL'
  | 'PENDING_APPROVAL'
  | 'UNDER_REVIEW'
  | 'APPROVED'
  | 'REJECTED'
  | 'CHANGES_REQUESTED';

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
