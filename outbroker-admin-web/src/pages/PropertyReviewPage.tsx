import { useCallback, useEffect, useState } from 'react';
import {
  AlertCircle,
  AlertTriangle,
  Archive,
  ArrowLeft,
  Ban,
  Building2,
  CalendarClock,
  Camera,
  CheckCircle2,
  Compass,
  ExternalLink,
  FileCheck2,
  FileText,
  FileX2,
  History,
  Image as ImageIcon,
  MapPin,
  MessageSquareWarning,
  PlayCircle,
  RefreshCw,
  RotateCcw,
  ShieldCheck,
  User,
  UserPlus,
  X,
  XCircle,
} from 'lucide-react';
import { DocumentStatusBadge, PropertyStatusBadge } from '../components/StatusBadges';
import { useAdminAuth } from '../context/AdminAuthContext';
import { useActiveOperationGuard } from '../context/AdminOperationGuardContext';
import { adminApprovalApi } from '../services/adminApprovalApi';
import {
  approveVerificationSubmission,
  fetchPrivateVerificationPhotoBlobUrl,
  listVerificationSubmissions,
  rejectVerificationSubmission,
} from '../services/adminVerificationApi';
import { ApiClientError } from '../services/apiClient';
import type {
  AdminVerificationSubmission,
  PropertyDocumentItem,
  PropertyReviewDetail,
  SignedDocumentAccess,
} from '../types/admin';
import {
  formatAdminDateTime,
  formatCurrencyInr,
  formatExactUtc,
  formatFileSize,
  formatWaitingDuration,
} from '../utils/dateFormat';

interface PropertyReviewPageProps {
  propertyId: number;
  onBack: () => void;
  onActionCompleted: () => void;
}

type PropertyModalAction =
  | 'APPROVE'
  | 'REJECT'
  | 'REQUEST_CHANGES'
  | 'SUSPEND'
  | 'REACTIVATE'
  | 'SOFT_DELETE'
  | null;
type DocumentModalAction = {
  doc: PropertyDocumentItem;
  action: 'VERIFY' | 'REJECT' | 'REQUEST_RESUBMISSION';
} | null;

function isSafePreviewUrl(url: string): boolean {
  const trimmed = url.trim();
  return (
    trimmed.startsWith('https://') ||
    trimmed.startsWith('http://') ||
    trimmed.startsWith('/')
  );
}

export function PropertyReviewPage({
  propertyId,
  onBack,
  onActionCompleted,
}: PropertyReviewPageProps) {
  const { accessToken, admin, isAdmin, isModerator, hasPermission } = useAdminAuth();
  const canModifyProperty = isAdmin || hasPermission('PROPERTY_LISTINGS', 'MODIFY');
  const canDeleteProperty = isAdmin || hasPermission('PROPERTY_LISTINGS', 'DELETE');

  const [detail, setDetail] = useState<PropertyReviewDetail | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [conflictError, setConflictError] = useState<string | null>(null);
  const [actionSuccess, setActionSuccess] = useState<string | null>(null);
  const [isMutating, setIsMutating] = useState(false);

  // Property decision modal state
  const [propertyModal, setPropertyModal] = useState<PropertyModalAction>(null);
  const [propertyNote, setPropertyNote] = useState('');
  const [propertyModalError, setPropertyModalError] = useState<string | null>(null);

  // Document verification modal state
  const [docModal, setDocModal] = useState<DocumentModalAction>(null);
  const [docReason, setDocReason] = useState('');
  const [docRemarks, setDocRemarks] = useState('');
  const [docModalError, setDocModalError] = useState<string | null>(null);

  // Signed document preview modal state
  const [signedPreview, setSignedPreview] = useState<SignedDocumentAccess | null>(null);
  const [loadingDocId, setLoadingDocId] = useState<number | null>(null);

  // Authenticated house photo blob URLs (revoked on cleanup/unmount)
  const [housePhotoBlobs, setHousePhotoBlobs] = useState<Record<number, string>>({});
  const [housePhotoErrors, setHousePhotoErrors] = useState<Record<number, string>>({});
  const [lightboxImage, setLightboxImage] = useState<{ url: string; label: string } | null>(null);

  // Independent Live CameraX GPS Verification submissions for this property
  const [verificationSubmissions, setVerificationSubmissions] = useState<AdminVerificationSubmission[]>([]);
  const [verificationLoading, setVerificationLoading] = useState(false);
  const [verificationPhotoUrl, setVerificationPhotoUrl] = useState<string | null>(null);
  const [verificationPhotoError, setVerificationPhotoError] = useState<string | null>(null);
  const [verificationRejectReason, setVerificationRejectReason] = useState('');
  const [showVerificationRejectBox, setShowVerificationRejectBox] = useState(false);
  const [verificationActionError, setVerificationActionError] = useState<string | null>(null);

  // Defer PWA Service Worker update reloads while any approval/document mutation or modal is active.
  useActiveOperationGuard(
    isMutating || propertyModal !== null || docModal !== null || loadingDocId !== null,
    'Property approval or document verification'
  );

  const loadVerifications = useCallback(async () => {
    if (!accessToken) return;
    if (!isAdmin && !hasPermission('VERIFICATION_LOGS', 'READ')) {
      setVerificationSubmissions([]);
      return;
    }
    setVerificationLoading(true);
    try {
      const all = await listVerificationSubmissions(accessToken, 'ALL');
      const matching = all
        .filter((s) => s.propertyId === propertyId)
        .sort((a, b) => b.id - a.id);
      setVerificationSubmissions(matching);
    } catch {
      // Keep dossier usable even if verification list endpoint returns empty/404 in isolated tests
      setVerificationSubmissions([]);
    } finally {
      setVerificationLoading(false);
    }
  }, [accessToken, hasPermission, isAdmin, propertyId]);

  const loadDetail = useCallback(async () => {
    if (!accessToken) return;
    setIsLoading(true);
    setError(null);
    setConflictError(null);
    try {
      const data = await adminApprovalApi.getPropertyDetail(accessToken, propertyId);
      setDetail(data);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to load property review dossier.');
    } finally {
      setIsLoading(false);
    }
  }, [accessToken, propertyId]);

  useEffect(() => {
    void loadDetail();
    void loadVerifications();
  }, [loadDetail, loadVerifications]);

  // Stream uploaded house photographs via authenticated Bearer fetch (cache: 'no-store') and revoke on cleanup
  useEffect(() => {
    if (!accessToken || !detail || detail.images.length === 0) {
      setHousePhotoBlobs({});
      setHousePhotoErrors({});
      return;
    }
    const controller = new AbortController();
    const createdUrls: string[] = [];
    let cancelled = false;

    const loadAllHousePhotos = async () => {
      const nextBlobs: Record<number, string> = {};
      const nextErrors: Record<number, string> = {};

      await Promise.all(
        detail.images.map(async (img) => {
          if (!isSafePreviewUrl(img.imageUrl)) {
            nextErrors[img.id] = 'Unsupported media reference';
            return;
          }
          try {
            const blobUrl = await adminApprovalApi.fetchPropertyImageBlobUrl(
              accessToken,
              img.imageUrl,
              controller.signal
            );
            if (cancelled) {
              URL.revokeObjectURL(blobUrl);
              return;
            }
            createdUrls.push(blobUrl);
            nextBlobs[img.id] = blobUrl;
          } catch (err) {
            if (!cancelled) {
              nextErrors[img.id] =
                err instanceof Error ? err.message : 'Unable to load house photo.';
            }
          }
        })
      );

      if (!cancelled) {
        setHousePhotoBlobs(nextBlobs);
        setHousePhotoErrors(nextErrors);
      }
    };

    void loadAllHousePhotos();
    return () => {
      cancelled = true;
      controller.abort();
      createdUrls.forEach((url) => URL.revokeObjectURL(url));
    };
  }, [accessToken, detail]);

  const latestVerification = verificationSubmissions[0] ?? null;

  // Stream latest live CameraX GPS verification photo via private authenticated endpoint (cache: 'no-store')
  useEffect(() => {
    if (!accessToken || !latestVerification) {
      setVerificationPhotoUrl(null);
      setVerificationPhotoError(null);
      return;
    }
    const controller = new AbortController();
    let activeBlobUrl: string | null = null;
    let cancelled = false;

    const loadLiveProof = async () => {
      setVerificationPhotoError(null);
      try {
        const blobUrl = await fetchPrivateVerificationPhotoBlobUrl(
          accessToken,
          latestVerification.id,
          controller.signal
        );
        if (cancelled) {
          URL.revokeObjectURL(blobUrl);
          return;
        }
        activeBlobUrl = blobUrl;
        setVerificationPhotoUrl(blobUrl);
      } catch (err) {
        if (!cancelled) {
          setVerificationPhotoUrl(null);
          setVerificationPhotoError(
            err instanceof Error ? err.message : 'Unable to load live verification photo.'
          );
        }
      }
    };

    void loadLiveProof();
    return () => {
      cancelled = true;
      controller.abort();
      if (activeBlobUrl) {
        URL.revokeObjectURL(activeBlobUrl);
      }
    };
  }, [accessToken, latestVerification]);

  const handleIndependentVerificationApprove = async () => {
    if (!accessToken || !latestVerification) return;
    setIsMutating(true);
    setVerificationActionError(null);
    setActionSuccess(null);
    try {
      await approveVerificationSubmission(
        accessToken,
        latestVerification.id,
        'Live CameraX GPS verification approved from Property Review Dossier.'
      );
      setActionSuccess(
        'Live CameraX GPS verification approved independently. Property listing status remains unchanged until you separately approve the Property.'
      );
      await Promise.all([loadDetail(), loadVerifications()]);
      onActionCompleted();
    } catch (err) {
      setVerificationActionError(
        err instanceof Error ? err.message : 'Unable to approve live verification submission.'
      );
    } finally {
      setIsMutating(false);
    }
  };

  const handleIndependentVerificationReject = async () => {
    if (!accessToken || !latestVerification) return;
    const reason = verificationRejectReason.trim();
    if (reason.length < 5) {
      setVerificationActionError('Please enter a verification rejection reason (minimum 5 characters).');
      return;
    }
    setIsMutating(true);
    setVerificationActionError(null);
    setActionSuccess(null);
    try {
      await rejectVerificationSubmission(accessToken, latestVerification.id, reason);
      setVerificationRejectReason('');
      setShowVerificationRejectBox(false);
      setActionSuccess(
        'Live CameraX GPS verification rejected independently. Owner must recapture live GPS proof.'
      );
      await Promise.all([loadDetail(), loadVerifications()]);
      onActionCompleted();
    } catch (err) {
      setVerificationActionError(
        err instanceof Error ? err.message : 'Unable to reject live verification submission.'
      );
    } finally {
      setIsMutating(false);
    }
  };

  const handleMutationError = (err: unknown, fallback: string) => {
    if (err instanceof ApiClientError && err.status === 409) {
      setConflictError(
        err.message ||
          'This property was updated by another session. Refresh to load the latest version before retrying.'
      );
      return;
    }
    setError(err instanceof Error ? err.message : fallback);
  };

  const handleStartReview = async () => {
    if (!accessToken || !detail) return;
    setIsMutating(true);
    setError(null);
    setConflictError(null);
    setActionSuccess(null);
    try {
      const updated = await adminApprovalApi.startReview(
        accessToken,
        propertyId,
        detail.property.version
      );
      setDetail(updated);
      setActionSuccess('Property moved to Under Review and assigned to your review session.');
      onActionCompleted();
    } catch (err) {
      handleMutationError(err, 'Unable to start review for this property.');
    } finally {
      setIsMutating(false);
    }
  };

  const handleAssignToMe = async () => {
    if (!accessToken || !detail) return;
    setIsMutating(true);
    setError(null);
    setConflictError(null);
    setActionSuccess(null);
    try {
      const updated = await adminApprovalApi.assignAdmin(
        accessToken,
        propertyId,
        admin?.id,
        detail.property.version
      );
      setDetail(updated);
      setActionSuccess(`Assigned review ownership to ${admin?.fullName ?? 'current administrator'}.`);
      onActionCompleted();
    } catch (err) {
      handleMutationError(err, 'Unable to assign administrator.');
    } finally {
      setIsMutating(false);
    }
  };

  const openPropertyModal = (action: PropertyModalAction) => {
    setPropertyModal(action);
    setPropertyNote('');
    setPropertyModalError(null);
  };

  const submitPropertyDecision = async () => {
    if (!accessToken || !detail || !propertyModal) return;
    const trimmedNote = propertyNote.trim();
    const requiresMandatoryReason =
      propertyModal === 'REJECT' ||
      propertyModal === 'REQUEST_CHANGES' ||
      propertyModal === 'SUSPEND' ||
      propertyModal === 'SOFT_DELETE';
    if (requiresMandatoryReason && trimmedNote.length < 5) {
      setPropertyModalError(
        'Please provide a clear reason or instructions (minimum 5 characters) for the audit log.'
      );
      return;
    }

    setIsMutating(true);
    setPropertyModalError(null);
    setError(null);
    setConflictError(null);
    setActionSuccess(null);
    try {
      let updated: PropertyReviewDetail;
      if (propertyModal === 'APPROVE') {
        updated = await adminApprovalApi.approveProperty(
          accessToken,
          propertyId,
          trimmedNote || 'Verified and approved by administrator.',
          detail.property.version
        );
        setActionSuccess(
          'Property approved and published. It is now eligible for customer search.'
        );
      } else if (propertyModal === 'REJECT') {
        updated = await adminApprovalApi.rejectProperty(
          accessToken,
          propertyId,
          trimmedNote,
          detail.property.version
        );
        setActionSuccess('Property rejected. Submitter has been notified with the rejection reason.');
      } else if (propertyModal === 'REQUEST_CHANGES') {
        updated = await adminApprovalApi.requestChanges(
          accessToken,
          propertyId,
          trimmedNote,
          detail.property.version
        );
        setActionSuccess(
          'Changes requested. Listing remains hidden until the owner resubmits and receives approval.'
        );
      } else if (propertyModal === 'SUSPEND') {
        updated = await adminApprovalApi.suspendProperty(
          accessToken,
          propertyId,
          trimmedNote,
          detail.property.version
        );
        setActionSuccess('Property suspended and removed from public customer search.');
      } else if (propertyModal === 'REACTIVATE') {
        updated = await adminApprovalApi.reactivateProperty(
          accessToken,
          propertyId,
          trimmedNote || 'Reactivated for fresh verification by administrator.',
          detail.property.version
        );
        setActionSuccess('Property reactivated to Pending Approval for fresh verification.');
      } else {
        updated = await adminApprovalApi.softDeleteProperty(
          accessToken,
          propertyId,
          trimmedNote,
          detail.property.version
        );
        setActionSuccess(
          'Property archived (soft-deleted). All approval, document, GPS, and admin audit records remain immutably preserved.'
        );
      }
      setDetail(updated);
      setPropertyModal(null);
      setPropertyNote('');
      onActionCompleted();
    } catch (err) {
      if (err instanceof ApiClientError && err.status === 409) {
        setPropertyModal(null);
        setConflictError(
          err.message ||
            'Version conflict detected (HTTP 409). Refresh to review the latest state.'
        );
      } else {
        setPropertyModalError(
          err instanceof Error ? err.message : 'Unable to save administrator decision.'
        );
      }
    } finally {
      setIsMutating(false);
    }
  };

  const handleOpenDocumentPreview = async (doc: PropertyDocumentItem) => {
    if (!accessToken) return;
    setLoadingDocId(doc.id);
    setError(null);
    try {
      const signed = await adminApprovalApi.getSignedDocumentAccess(accessToken, doc.id);
      setSignedPreview(signed);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to generate signed document link.');
    } finally {
      setLoadingDocId(null);
    }
  };

  const openDocumentModal = (
    doc: PropertyDocumentItem,
    action: 'VERIFY' | 'REJECT' | 'REQUEST_RESUBMISSION'
  ) => {
    setDocModal({ doc, action });
    setDocReason('');
    setDocRemarks('');
    setDocModalError(null);
  };

  const submitDocumentDecision = async () => {
    if (!accessToken || !docModal) return;
    const trimmedReason = docReason.trim();
    const trimmedRemarks = docRemarks.trim();

    if (
      (docModal.action === 'REJECT' || docModal.action === 'REQUEST_RESUBMISSION') &&
      trimmedReason.length < 5
    ) {
      setDocModalError('A clear reason (at least 5 characters) is mandatory for this action.');
      return;
    }

    setIsMutating(true);
    setDocModalError(null);
    setActionSuccess(null);
    try {
      if (docModal.action === 'VERIFY') {
        await adminApprovalApi.verifyDocument(
          accessToken,
          docModal.doc.id,
          trimmedRemarks || undefined
        );
        setActionSuccess(`Document "${docModal.doc.fileName}" marked as VERIFIED.`);
      } else if (docModal.action === 'REJECT') {
        await adminApprovalApi.rejectDocument(
          accessToken,
          docModal.doc.id,
          trimmedReason,
          trimmedRemarks || undefined
        );
        setActionSuccess(`Document "${docModal.doc.fileName}" marked as REJECTED.`);
      } else {
        await adminApprovalApi.requestDocumentResubmission(
          accessToken,
          docModal.doc.id,
          trimmedReason,
          trimmedRemarks || undefined
        );
        setActionSuccess(
          `Resubmission requested for document "${docModal.doc.fileName}".`
        );
      }
      setDocModal(null);
      await loadDetail();
      onActionCompleted();
    } catch (err) {
      setDocModalError(
        err instanceof Error ? err.message : 'Unable to update document verification status.'
      );
    } finally {
      setIsMutating(false);
    }
  };

  if (isLoading && !detail) {
    return (
      <div className="space-y-4">
        <button
          type="button"
          onClick={onBack}
          className="inline-flex items-center gap-1.5 text-sm font-semibold text-[#52525B] hover:text-[#D32F2F]"
        >
          <ArrowLeft className="h-4 w-4" />
          Back to Queue
        </button>
        <div className="rounded-2xl border border-[#E4E4E7] bg-white p-8">
          <div className="h-6 w-64 animate-pulse rounded bg-[#F4F4F5]" />
          <div className="mt-4 grid grid-cols-1 gap-4 md:grid-cols-2">
            <div className="h-36 animate-pulse rounded-xl bg-[#F4F4F5]" />
            <div className="h-36 animate-pulse rounded-xl bg-[#F4F4F5]" />
          </div>
        </div>
      </div>
    );
  }

  if (error && !detail) {
    return (
      <div className="space-y-4">
        <button
          type="button"
          onClick={onBack}
          className="inline-flex items-center gap-1.5 text-sm font-semibold text-[#52525B] hover:text-[#D32F2F]"
        >
          <ArrowLeft className="h-4 w-4" />
          Back to Queue
        </button>
        <div
          role="alert"
          className="flex items-center justify-between gap-3 rounded-xl border border-red-200 bg-[#FFEBEE] p-5 text-sm text-[#B71C1C]"
        >
          <div className="flex items-center gap-2.5">
            <AlertCircle className="h-5 w-5 shrink-0 text-[#D32F2F]" />
            <span>{error}</span>
          </div>
          <button
            type="button"
            onClick={() => void loadDetail()}
            className="rounded-lg bg-white px-3 py-1.5 text-xs font-semibold text-[#D32F2F]"
          >
            Retry
          </button>
        </div>
      </div>
    );
  }

  if (!detail) return null;

  const { property, submitter, documents, images, amenities, approvalHistory, documentHistory } =
    detail;
  const gpsLogs = detail.gpsLogs ?? [];
  const normalizedStatus = property.status.toUpperCase();
  const isDeleted = normalizedStatus === 'DELETED';
  const isSuspended = normalizedStatus === 'SUSPENDED' || normalizedStatus === 'DEACTIVATED';
  const canStartReview =
    normalizedStatus === 'PENDING_APPROVAL' ||
    normalizedStatus === 'RESUBMITTED' ||
    normalizedStatus === 'CHANGES_REQUESTED';

  return (
    <div className="space-y-6 pb-10" data-testid="property-review-page">
      {/* Top Back Navigation & Sticky Decision Bar */}
      <div className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs">
        <div className="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
          <div className="space-y-1.5">
            <button
              type="button"
              onClick={onBack}
              data-testid="review-back-button"
              className="inline-flex items-center gap-1.5 text-xs font-semibold text-[#52525B] transition hover:text-[#D32F2F]"
            >
              <ArrowLeft className="h-3.5 w-3.5" aria-hidden="true" />
              Back to Approval Queue
            </button>
            <div className="flex flex-wrap items-center gap-2.5">
              <span className="rounded bg-[#F4F4F5] px-2 py-0.5 font-mono text-xs font-bold text-[#18181B]">
                PROP-{property.id}
              </span>
              <PropertyStatusBadge status={property.status} />
              <span className="text-xs text-[#71717A]">
                v{property.version} • Submission #{property.submissionCount}
              </span>
            </div>
            <h2 className="text-xl font-bold text-[#18181B]">{property.title}</h2>
          </div>

          {/* Primary Decision Actions */}
          <div className="flex flex-wrap items-center gap-2">
            {!isDeleted && canStartReview && canModifyProperty && (
              <button
                type="button"
                disabled={isMutating}
                onClick={() => void handleStartReview()}
                data-testid="action-start-review"
                className="inline-flex items-center gap-1.5 rounded-lg border border-blue-200 bg-blue-50 px-3.5 py-2 text-xs font-semibold text-blue-800 transition hover:bg-blue-100 disabled:opacity-60"
              >
                <PlayCircle className="h-4 w-4" aria-hidden="true" />
                Start Review
              </button>
            )}
            {!isDeleted && canModifyProperty && (
              <button
                type="button"
                disabled={isMutating}
                onClick={() => void handleAssignToMe()}
                data-testid="action-assign-me"
                className="inline-flex items-center gap-1.5 rounded-lg border border-[#E4E4E7] bg-white px-3.5 py-2 text-xs font-semibold text-[#18181B] transition hover:border-[#D32F2F] hover:text-[#D32F2F] disabled:opacity-60"
              >
                <UserPlus className="h-4 w-4" aria-hidden="true" />
                Assign to Me
              </button>
            )}
            {!isDeleted && !isSuspended && isAdmin && (
              <>
                <button
                  type="button"
                  disabled={isMutating}
                  onClick={() => openPropertyModal('REQUEST_CHANGES')}
                  data-testid="action-request-changes"
                  className="inline-flex items-center gap-1.5 rounded-lg border border-orange-200 bg-orange-50 px-3.5 py-2 text-xs font-semibold text-orange-800 transition hover:bg-orange-100 disabled:opacity-60"
                >
                  <MessageSquareWarning className="h-4 w-4" aria-hidden="true" />
                  Request Changes
                </button>
                <button
                  type="button"
                  disabled={isMutating}
                  onClick={() => openPropertyModal('REJECT')}
                  data-testid="action-reject-property"
                  className="inline-flex items-center gap-1.5 rounded-lg border border-red-200 bg-[#FFEBEE] px-3.5 py-2 text-xs font-semibold text-[#B71C1C] transition hover:bg-red-100 disabled:opacity-60"
                >
                  <XCircle className="h-4 w-4" aria-hidden="true" />
                  Reject
                </button>
                <button
                  type="button"
                  disabled={isMutating}
                  onClick={() => openPropertyModal('APPROVE')}
                  data-testid="action-approve-property"
                  className="inline-flex items-center gap-1.5 rounded-lg bg-emerald-600 px-4 py-2 text-xs font-semibold text-white transition hover:bg-emerald-700 disabled:opacity-60"
                >
                  <CheckCircle2 className="h-4 w-4" aria-hidden="true" />
                  Approve
                </button>
              </>
            )}
            {!isDeleted && !isSuspended && canModifyProperty && (
              <button
                type="button"
                disabled={isMutating}
                onClick={() => openPropertyModal('SUSPEND')}
                data-testid="action-suspend-property"
                className="inline-flex items-center gap-1.5 rounded-lg border border-zinc-300 bg-zinc-100 px-3 py-2 text-xs font-semibold text-zinc-800 transition hover:bg-zinc-200 disabled:opacity-60"
              >
                <Ban className="h-3.5 w-3.5" aria-hidden="true" />
                Suspend
              </button>
            )}
            {!isDeleted && isSuspended && canModifyProperty && (
              <button
                type="button"
                disabled={isMutating}
                onClick={() => openPropertyModal('REACTIVATE')}
                data-testid="action-reactivate-property"
                className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-3.5 py-2 text-xs font-semibold text-white transition hover:bg-blue-700 disabled:opacity-60"
              >
                <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
                Reactivate to Queue
              </button>
            )}
            {!isDeleted && canDeleteProperty && (
              <button
                type="button"
                disabled={isMutating}
                onClick={() => openPropertyModal('SOFT_DELETE')}
                data-testid="action-soft-delete-property"
                className="inline-flex items-center gap-1.5 rounded-lg border border-red-300 bg-white px-3 py-2 text-xs font-semibold text-[#B71C1C] transition hover:bg-[#FFEBEE] disabled:opacity-60"
              >
                <Archive className="h-3.5 w-3.5" aria-hidden="true" />
                Archive / Soft-Delete
              </button>
            )}
            {isModerator && (
              <span
                data-testid="property-review-moderator-lock"
                className="inline-flex items-center gap-1.5 rounded-lg border border-amber-200 bg-amber-50 px-3 py-1.5 text-xs font-semibold text-amber-900"
              >
                Approve / Reject / Document Verification: ADMIN Only
              </span>
            )}
          </div>
        </div>

        {/* Status Feedback Banners */}
        {conflictError && (
          <div
            role="alert"
            data-testid="optimistic-lock-conflict-banner"
            className="mt-4 flex flex-col gap-2 rounded-xl border border-amber-300 bg-amber-50 px-4 py-3 text-sm text-amber-900 sm:flex-row sm:items-center sm:justify-between"
          >
            <div className="flex items-center gap-2.5">
              <AlertTriangle className="h-4 w-4 shrink-0 text-amber-700" aria-hidden="true" />
              <span>{conflictError}</span>
            </div>
            <button
              type="button"
              onClick={() => void loadDetail()}
              data-testid="conflict-refresh-button"
              className="inline-flex items-center gap-1.5 rounded-lg bg-amber-700 px-3 py-1.5 text-xs font-semibold text-white hover:bg-amber-800"
            >
              <RefreshCw className="h-3.5 w-3.5" />
              Refresh Latest State
            </button>
          </div>
        )}

        {error && (
          <div
            role="alert"
            className="mt-4 flex items-center gap-2 rounded-xl border border-red-200 bg-[#FFEBEE] px-4 py-3 text-sm text-[#B71C1C]"
          >
            <AlertCircle className="h-4 w-4 shrink-0 text-[#D32F2F]" aria-hidden="true" />
            <span>{error}</span>
          </div>
        )}

        {actionSuccess && (
          <div
            role="status"
            data-testid="review-action-success"
            className="mt-4 flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-800"
          >
            <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" aria-hidden="true" />
            <span>{actionSuccess}</span>
          </div>
        )}
      </div>

      {/* Sections A, B, C Grid */}
      <div className="grid grid-cols-1 gap-5 lg:grid-cols-3">
        {/* SECTION A: Property Information (Spans 2 columns on desktop) */}
        <section
          className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs lg:col-span-2"
          aria-labelledby="section-a-heading"
        >
          <div className="flex items-center gap-2 border-b border-[#E4E4E7] pb-3">
            <Building2 className="h-4 w-4 text-[#D32F2F]" aria-hidden="true" />
            <h3 id="section-a-heading" className="text-sm font-bold uppercase tracking-wide text-[#18181B]">
              Section A • Property Information
            </h3>
          </div>

          <div className="mt-4 grid grid-cols-2 gap-4 text-sm sm:grid-cols-4">
            <div>
              <p className="text-xs text-[#71717A]">Purpose</p>
              <p className="font-semibold text-[#18181B]">{property.purpose}</p>
            </div>
            <div>
              <p className="text-xs text-[#71717A]">Property Type</p>
              <p className="font-semibold text-[#18181B]">
                {property.propertyType.replace(/_/g, ' ')}
              </p>
            </div>
            <div>
              <p className="text-xs text-[#71717A]">Listing Price</p>
              <p className="font-bold text-[#D32F2F]">{formatCurrencyInr(property.priceAmount)}</p>
            </div>
            <div>
              <p className="text-xs text-[#71717A]">Security Deposit</p>
              <p className="font-semibold text-[#18181B]">
                {formatCurrencyInr(property.depositAmount)}
              </p>
            </div>
            <div>
              <p className="text-xs text-[#71717A]">Configuration</p>
              <p className="font-semibold text-[#18181B]">
                {property.bhk} BHK • {property.bathrooms} Bath
              </p>
            </div>
            <div>
              <p className="text-xs text-[#71717A]">Built-up Area</p>
              <p className="font-semibold text-[#18181B]">{property.areaSqft} sq.ft</p>
            </div>
            <div>
              <p className="text-xs text-[#71717A]">Furnishing</p>
              <p className="font-semibold text-[#18181B]">
                {property.furnishing.replace(/_/g, ' ')}
              </p>
            </div>
            <div>
              <p className="text-xs text-[#71717A]">GPS Geofence</p>
              <p className="font-semibold text-[#18181B]">
                {property.locationVerified ? (
                  <span className="text-emerald-700">Location Verified</span>
                ) : (
                  <span className="text-amber-700">Unverified</span>
                )}
              </p>
            </div>
          </div>

          <div className="mt-4 rounded-xl bg-[#F8F9FA] p-3.5 text-sm">
            <div className="flex items-start gap-2">
              <MapPin className="mt-0.5 h-4 w-4 shrink-0 text-[#D32F2F]" aria-hidden="true" />
              <div>
                <p className="font-semibold text-[#18181B]">
                  {property.address || `${property.locality}, ${property.city}`}
                </p>
                <p className="text-xs text-[#52525B]">
                  {[property.locality, property.city, property.state].filter(Boolean).join(', ')} •
                  Coords: <span className="font-mono">{property.latitude.toFixed(5)}, {property.longitude.toFixed(5)}</span>
                </p>
              </div>
            </div>
          </div>

          <div className="mt-4">
            <p className="text-xs font-semibold uppercase tracking-wide text-[#71717A]">
              Description
            </p>
            <p className="mt-1 whitespace-pre-line text-sm leading-relaxed text-[#3F3F46]">
              {property.description || 'No description provided by submitter.'}
            </p>
          </div>

          {amenities.length > 0 && (
            <div className="mt-4">
              <p className="text-xs font-semibold uppercase tracking-wide text-[#71717A]">
                Amenities ({amenities.length})
              </p>
              <div className="mt-2 flex flex-wrap gap-1.5">
                {amenities.map((item) => (
                  <span
                    key={item}
                    className="rounded-full border border-[#E4E4E7] bg-[#F8F9FA] px-2.5 py-0.5 text-xs font-medium text-[#3F3F46]"
                  >
                    {item}
                  </span>
                ))}
              </div>
            </div>
          )}

          {/* Property House Photographs Gallery (Category A — Authenticated Private Fetch) */}
          <div className="mt-5" data-testid="property-house-photos-section">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wide text-[#71717A]">
                <ImageIcon className="h-3.5 w-3.5" aria-hidden="true" />
                Submitted House Photographs ({images.length})
              </div>
              <span className="rounded-full bg-[#F4F4F5] px-2.5 py-0.5 text-[11px] font-medium text-[#52525B]">
                {property.status === 'APPROVED'
                  ? 'Visible in Public Discover'
                  : 'Private until Property Approval'}
              </span>
            </div>
            {images.length > 0 ? (
              <div className="mt-2.5 grid grid-cols-2 gap-3 sm:grid-cols-3">
                {images.map((img) => {
                  const blobUrl = housePhotoBlobs[img.id];
                  const photoErr = housePhotoErrors[img.id];
                  const label = img.cover ? 'Cover House Photo' : `House Photo #${img.sortOrder + 1}`;
                  return (
                    <div
                      key={img.id}
                      data-testid={`house-photo-card-${img.id}`}
                      className="overflow-hidden rounded-xl border border-[#E4E4E7] bg-[#F8F9FA]"
                    >
                      {blobUrl ? (
                        <button
                          type="button"
                          onClick={() => setLightboxImage({ url: blobUrl, label })}
                          className="block w-full text-left focus:outline-none focus:ring-2 focus:ring-[#D32F2F]"
                        >
                          <img
                            src={blobUrl}
                            alt={label}
                            data-testid={`house-photo-img-${img.id}`}
                            className="h-32 w-full object-cover transition hover:opacity-90"
                          />
                        </button>
                      ) : photoErr ? (
                        <div className="flex h-32 items-center justify-center px-2 text-center text-xs text-[#B71C1C]">
                          {photoErr}
                        </div>
                      ) : (
                        <div className="flex h-32 items-center justify-center text-xs text-[#71717A]">
                          Loading secure photo...
                        </div>
                      )}
                      <div className="flex items-center justify-between px-2.5 py-1.5 text-[11px] text-[#52525B]">
                        <span className="font-medium">{img.cover ? 'Cover Photo' : `Photo #${img.sortOrder + 1}`}</span>
                        <span className="font-semibold">{img.verificationStatus}</span>
                      </div>
                    </div>
                  );
                })}
              </div>
            ) : (
              <p className="mt-1.5 text-xs italic text-[#71717A]">
                No house photographs uploaded for this submission yet.
              </p>
            )}
          </div>
        </section>

        {/* Right Column: Section B (Submitter) & Section C (Submission Metadata) */}
        <div className="space-y-5">
          {/* SECTION B: Submitter Information */}
          <section
            className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs"
            aria-labelledby="section-b-heading"
          >
            <div className="flex items-center gap-2 border-b border-[#E4E4E7] pb-3">
              <User className="h-4 w-4 text-[#D32F2F]" aria-hidden="true" />
              <h3 id="section-b-heading" className="text-sm font-bold uppercase tracking-wide text-[#18181B]">
                Section B • Submitter Information
              </h3>
            </div>
            <dl className="mt-3.5 space-y-2 text-sm">
              <div className="flex justify-between gap-2">
                <dt className="text-[#71717A]">Name</dt>
                <dd className="font-semibold text-[#18181B]">{submitter.fullName}</dd>
              </div>
              <div className="flex justify-between gap-2">
                <dt className="text-[#71717A]">Submitter ID</dt>
                <dd className="font-mono text-xs font-semibold text-[#18181B]">
                  UID-{submitter.id}
                </dd>
              </div>
              <div className="flex justify-between gap-2">
                <dt className="text-[#71717A]">Account Role</dt>
                <dd className="font-semibold text-[#D32F2F]">{submitter.role}</dd>
              </div>
              <div className="flex justify-between gap-2">
                <dt className="text-[#71717A]">Email</dt>
                <dd className="truncate font-medium text-[#18181B]">{submitter.email}</dd>
              </div>
              <div className="flex justify-between gap-2">
                <dt className="text-[#71717A]">Phone</dt>
                <dd className="font-medium text-[#18181B]">{submitter.phone || '—'}</dd>
              </div>
              <div className="flex justify-between gap-2">
                <dt className="text-[#71717A]">City</dt>
                <dd className="font-medium text-[#18181B]">{submitter.city || '—'}</dd>
              </div>
              <div className="flex justify-between gap-2">
                <dt className="text-[#71717A]">Verification</dt>
                <dd className="text-xs font-semibold text-[#3F3F46]">
                  {submitter.emailVerified ? 'Email ✓' : 'Email ○'} •{' '}
                  {submitter.phoneVerified ? 'Phone ✓' : 'Phone ○'}
                </dd>
              </div>
            </dl>
          </section>

          {/* SECTION C: Submission & Lifecycle Metadata */}
          <section
            className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs"
            aria-labelledby="section-c-heading"
          >
            <div className="flex items-center gap-2 border-b border-[#E4E4E7] pb-3">
              <CalendarClock className="h-4 w-4 text-[#D32F2F]" aria-hidden="true" />
              <h3 id="section-c-heading" className="text-sm font-bold uppercase tracking-wide text-[#18181B]">
                Section C • Submission Tracking
              </h3>
            </div>
            <dl className="mt-3.5 space-y-2.5 text-sm">
              <div className="flex justify-between gap-2">
                <dt className="text-[#71717A]">Current Status</dt>
                <dd>
                  <PropertyStatusBadge status={property.status} />
                </dd>
              </div>
              <div className="flex justify-between gap-2">
                <dt className="text-[#71717A]">Submitted At</dt>
                <dd className="text-right text-xs font-medium tabular-nums text-[#18181B]">
                  <div>{formatAdminDateTime(property.submittedAt)}</div>
                  <div className="font-mono text-[10px] text-[#71717A]" data-testid="property-submitted-utc">
                    {formatExactUtc(property.submittedAt)}
                  </div>
                </dd>
              </div>
              <div className="flex justify-between gap-2">
                <dt className="text-[#71717A]">Waiting Duration</dt>
                <dd className="font-semibold tabular-nums text-amber-800">
                  {formatWaitingDuration(property.submittedAt)}
                </dd>
              </div>
              <div className="flex justify-between gap-2">
                <dt className="text-[#71717A]">Last Updated</dt>
                <dd className="text-right text-xs tabular-nums text-[#3F3F46]">
                  {formatAdminDateTime(property.updatedAt)}
                </dd>
              </div>
              <div className="flex justify-between gap-2">
                <dt className="text-[#71717A]">Assigned Admin</dt>
                <dd className="font-medium text-[#18181B]">
                  {detail.assignedAdminName ?? (
                    <span className="italic text-[#71717A]">Unassigned</span>
                  )}
                </dd>
              </div>
              {detail.reviewStartedAt && (
                <div className="flex justify-between gap-2">
                  <dt className="text-[#71717A]">Review Started</dt>
                  <dd className="text-right text-xs tabular-nums text-[#3F3F46]">
                    {formatAdminDateTime(detail.reviewStartedAt)}
                  </dd>
                </div>
              )}
              {property.approvedAt && (
                <div className="flex justify-between gap-2">
                  <dt className="text-[#71717A]">Approved At</dt>
                  <dd className="text-right text-xs font-semibold tabular-nums text-emerald-700">
                    {formatAdminDateTime(property.approvedAt)}
                  </dd>
                </div>
              )}
              {detail.rejectedAt && (
                <div className="flex justify-between gap-2">
                  <dt className="text-[#71717A]">Rejected At</dt>
                  <dd className="text-right text-xs font-semibold tabular-nums text-[#B71C1C]">
                    {formatAdminDateTime(detail.rejectedAt)}
                  </dd>
                </div>
              )}
              {detail.resubmittedAt && (
                <div className="flex justify-between gap-2">
                  <dt className="text-[#71717A]">Last Resubmitted</dt>
                  <dd className="text-right text-xs tabular-nums text-[#3F3F46]">
                    {formatAdminDateTime(detail.resubmittedAt)}
                  </dd>
                </div>
              )}
              {property.deletedAt && (
                <div className="rounded-lg border border-zinc-300 bg-zinc-100 p-2.5 text-xs text-zinc-800">
                  <span className="font-bold">Archived (Soft-Deleted) At: </span>
                  <span className="font-mono">{formatExactUtc(property.deletedAt)}</span>
                  {property.deletionReason && (
                    <p className="mt-1">Reason: {property.deletionReason}</p>
                  )}
                </div>
              )}
              {property.rejectionReason && (
                <div className="rounded-lg border border-red-200 bg-[#FFEBEE] p-2.5 text-xs text-[#B71C1C]">
                  <span className="font-bold">Latest Decision Note: </span>
                  {property.rejectionReason}
                </div>
              )}
            </dl>
          </section>
        </div>
      </div>

      {/* INDEPENDENT LIVE CAMERAX GPS VERIFICATION PROOF (Category B) */}
      <section
        className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs"
        aria-labelledby="section-live-verification-heading"
        data-testid="live-verification-proof-section"
      >
        <div className="flex flex-col gap-2 border-b border-[#E4E4E7] pb-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex items-center gap-2">
            <Camera className="h-4 w-4 text-[#D32F2F]" aria-hidden="true" />
            <h3
              id="section-live-verification-heading"
              className="text-sm font-bold uppercase tracking-wide text-[#18181B]"
            >
              Live CameraX GPS Verification Proof (Independent Approval)
            </h3>
          </div>
          <div className="flex flex-wrap items-center gap-2 text-xs">
            <span
              data-testid="dossier-verification-status-badge"
              className={`rounded-full px-2.5 py-0.5 font-semibold ${
                latestVerification?.status === 'APPROVED' || property.locationVerified
                  ? 'bg-emerald-50 text-emerald-700 border border-emerald-200'
                  : latestVerification?.status === 'PENDING_ADMIN_REVIEW'
                    ? 'bg-amber-50 text-amber-800 border border-amber-200'
                    : latestVerification?.status === 'REJECTED' ||
                        latestVerification?.status === 'AUTO_REJECTED'
                      ? 'bg-[#FFEBEE] text-[#B71C1C] border border-red-200'
                      : 'bg-zinc-100 text-zinc-700 border border-zinc-200'
              }`}
            >
              Verification: {latestVerification?.status ?? (property.locationVerified ? 'APPROVED' : 'NOT SUBMITTED')}
            </span>
            <span className="rounded-full border border-[#E4E4E7] bg-[#F8F9FA] px-2.5 py-0.5 font-semibold text-[#3F3F46]">
              Property Listing: {property.status}
            </span>
          </div>
        </div>

        <p className="mt-3 text-xs text-[#52525B]">
          <strong>Two Independent Approvals:</strong> Approving Live Verification updates GPS verification status only and{' '}
          <strong>never</strong> publishes the property listing. Approving the Property above publishes the listing and its house photos only after Live Verification is approved.
        </p>

        {verificationActionError && (
          <div className="mt-3 rounded-lg border border-red-200 bg-[#FFEBEE] px-3 py-2 text-xs text-[#B71C1C]">
            {verificationActionError}
          </div>
        )}

        {verificationLoading ? (
          <div className="py-6 text-center text-xs text-[#71717A]">
            Loading live CameraX GPS verification submissions...
          </div>
        ) : !latestVerification ? (
          <div className="mt-3 rounded-xl border border-dashed border-[#E4E4E7] bg-[#F8F9FA] p-4 text-xs text-[#52525B]">
            No live CameraX GPS verification photo has been submitted for this property yet. The Owner must capture a live on-site photo from the Android app before the property can be approved.
          </div>
        ) : (
          <div className="mt-4 grid grid-cols-1 gap-4 md:grid-cols-3">
            <div className="overflow-hidden rounded-xl border border-[#E4E4E7] bg-[#F8F9FA]">
              {verificationPhotoUrl ? (
                <button
                  type="button"
                  onClick={() =>
                    setLightboxImage({
                      url: verificationPhotoUrl,
                      label: `Live CameraX Verification Proof #${latestVerification.id}`,
                    })
                  }
                  className="block w-full text-left focus:outline-none focus:ring-2 focus:ring-[#D32F2F]"
                >
                  <img
                    src={verificationPhotoUrl}
                    alt={`Live CameraX GPS verification proof #${latestVerification.id}`}
                    data-testid="dossier-live-verification-img"
                    className="h-48 w-full object-cover"
                  />
                </button>
              ) : (
                <div className="flex h-48 items-center justify-center px-3 text-center text-xs text-[#71717A]">
                  {verificationPhotoError ?? 'Streaming private verification proof...'}
                </div>
              )}
              <div className="border-t border-[#E4E4E7] px-3 py-1.5 text-[11px] font-medium text-[#52525B]">
                Private CameraX Capture #{latestVerification.id} (no-store)
              </div>
            </div>

            <div className="space-y-2 md:col-span-2">
              <dl className="grid grid-cols-2 gap-2 rounded-xl border border-[#E4E4E7] bg-[#F8F9FA] p-3 text-xs sm:grid-cols-3">
                <div>
                  <dt className="text-[#71717A]">Captured GPS</dt>
                  <dd className="font-mono font-semibold text-[#18181B]">
                    {latestVerification.capturedLat.toFixed(5)}, {latestVerification.capturedLng.toFixed(5)}
                  </dd>
                </div>
                <div>
                  <dt className="text-[#71717A]">Distance to Pin</dt>
                  <dd className="font-semibold text-[#18181B]">
                    {latestVerification.distanceMeters != null
                      ? `${latestVerification.distanceMeters.toFixed(1)} m`
                      : '—'}{' '}
                    (max {latestVerification.geofenceRadiusMeters} m)
                  </dd>
                </div>
                <div>
                  <dt className="text-[#71717A]">GPS Accuracy</dt>
                  <dd className="font-semibold text-[#18181B]">
                    ±{latestVerification.accuracyMeters.toFixed(1)} m
                  </dd>
                </div>
                <div>
                  <dt className="text-[#71717A]">Photo SHA-256</dt>
                  <dd className="font-mono font-semibold text-[#18181B]">
                    {latestVerification.sha256 ? `${latestVerification.sha256.slice(0, 12)}…` : '—'}
                  </dd>
                </div>
                <div>
                  <dt className="text-[#71717A]">Captured At</dt>
                  <dd className="font-medium text-[#18181B]">
                    {formatAdminDateTime(latestVerification.capturedAt)}
                  </dd>
                </div>
                <div>
                  <dt className="text-[#71717A]">Challenge Nonce</dt>
                  <dd className="truncate font-mono font-semibold text-[#18181B]">
                    {latestVerification.nonce || '—'}
                  </dd>
                </div>
              </dl>

              {latestVerification.rejectionReason && (
                <div className="rounded-lg border border-red-200 bg-[#FFEBEE] px-3 py-2 text-xs text-[#B71C1C]">
                  <strong>Verification Rejection Note:</strong> {latestVerification.rejectionReason}
                </div>
              )}

              {isAdmin && latestVerification.status === 'PENDING_ADMIN_REVIEW' && (
                <div className="space-y-2 pt-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <button
                      type="button"
                      disabled={isMutating}
                      onClick={() => void handleIndependentVerificationApprove()}
                      data-testid="dossier-approve-verification-btn"
                      className="inline-flex items-center gap-1.5 rounded-lg bg-emerald-600 px-3.5 py-2 text-xs font-semibold text-white transition hover:bg-emerald-700 disabled:opacity-60"
                    >
                      <CheckCircle2 className="h-3.5 w-3.5" aria-hidden="true" />
                      Approve Live Verification Only
                    </button>
                    <button
                      type="button"
                      disabled={isMutating}
                      onClick={() => setShowVerificationRejectBox((v) => !v)}
                      data-testid="dossier-reject-verification-toggle-btn"
                      className="inline-flex items-center gap-1.5 rounded-lg border border-red-200 bg-[#FFEBEE] px-3.5 py-2 text-xs font-semibold text-[#B71C1C] transition hover:bg-red-100 disabled:opacity-60"
                    >
                      <XCircle className="h-3.5 w-3.5" aria-hidden="true" />
                      Reject Live Verification
                    </button>
                  </div>
                  {showVerificationRejectBox && (
                    <div className="flex flex-col gap-2 rounded-xl border border-red-200 bg-[#FFEBEE]/50 p-3 sm:flex-row">
                      <input
                        type="text"
                        value={verificationRejectReason}
                        onChange={(e) => setVerificationRejectReason(e.target.value)}
                        placeholder="Enter reason for rejecting live GPS photo (min 5 chars)..."
                        className="flex-1 rounded-lg border border-[#E4E4E7] bg-white px-3 py-1.5 text-xs text-[#18181B]"
                      />
                      <button
                        type="button"
                        disabled={isMutating}
                        onClick={() => void handleIndependentVerificationReject()}
                        data-testid="dossier-reject-verification-confirm-btn"
                        className="rounded-lg bg-[#B71C1C] px-3 py-1.5 text-xs font-semibold text-white hover:bg-red-800 disabled:opacity-60"
                      >
                        Confirm Rejection
                      </button>
                    </div>
                  )}
                </div>
              )}
            </div>
          </div>
        )}
      </section>

      {/* SECTION D: Document Verification Module */}
      <section
        className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs"
        aria-labelledby="section-d-heading"
        data-testid="document-verification-section"
      >
        <div className="flex flex-col gap-2 border-b border-[#E4E4E7] pb-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex items-center gap-2">
            <ShieldCheck className="h-4 w-4 text-[#D32F2F]" aria-hidden="true" />
            <h3 id="section-d-heading" className="text-sm font-bold uppercase tracking-wide text-[#18181B]">
              Section D • Private Ownership Document Verification ({documents.length})
            </h3>
          </div>
          <span className="text-xs text-[#52525B]">
            Private files are never publicly linked — access uses short-lived signed admin URLs.
          </span>
        </div>

        {documents.length === 0 ? (
          <div className="py-8 text-center text-sm text-[#52525B]">
            No ownership or identity documents have been uploaded for this property yet.
          </div>
        ) : (
          <div className="mt-4 space-y-3">
            {documents.map((doc) => (
              <div
                key={doc.id}
                data-testid={`document-card-${doc.id}`}
                className="rounded-xl border border-[#E4E4E7] bg-[#F8F9FA] p-4"
              >
                <div className="flex flex-col gap-3 lg:flex-row lg:items-start lg:justify-between">
                  <div className="space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <FileText className="h-4 w-4 text-[#D32F2F]" aria-hidden="true" />
                      <span className="font-mono text-xs font-bold text-[#52525B]">
                        DOC-{doc.id}
                      </span>
                      <span className="text-sm font-bold text-[#18181B]">{doc.fileName}</span>
                      <DocumentStatusBadge status={doc.verificationStatus} />
                    </div>
                    <p className="text-xs text-[#52525B]">
                      Type: <strong className="text-[#18181B]">{doc.documentType.replace(/_/g, ' ')}</strong> •{' '}
                      {doc.mimeType} • {formatFileSize(doc.fileSizeBytes)}
                    </p>
                    <p className="text-xs text-[#52525B]">
                      Uploaded by <strong className="text-[#18181B]">{doc.uploadedByName}</strong> on{' '}
                      {formatAdminDateTime(doc.uploadedAt)}{' '}
                      <span className="font-mono text-[11px] text-[#71717A]">
                        ({formatExactUtc(doc.uploadedAt)})
                      </span>
                    </p>
                    {doc.verifiedByName && (
                      <p className="text-xs text-emerald-700">
                        Reviewed by <strong>{doc.verifiedByName}</strong> at{' '}
                        {formatAdminDateTime(doc.verifiedAt)}
                      </p>
                    )}
                    {doc.rejectionReason && (
                      <p className="rounded bg-[#FFEBEE] px-2.5 py-1 text-xs text-[#B71C1C]">
                        <strong>Reason:</strong> {doc.rejectionReason}
                      </p>
                    )}
                    {doc.adminNote && (
                      <p className="text-xs text-[#3F3F46]">
                        <strong>Admin Remarks:</strong> {doc.adminNote}
                      </p>
                    )}
                  </div>

                  {/* Document Verification Action Buttons */}
                  <div className="flex flex-wrap items-center gap-2">
                    <button
                      type="button"
                      disabled={loadingDocId === doc.id}
                      onClick={() => void handleOpenDocumentPreview(doc)}
                      data-testid={`doc-view-btn-${doc.id}`}
                      className="inline-flex items-center gap-1.5 rounded-lg border border-[#E4E4E7] bg-white px-3 py-1.5 text-xs font-semibold text-[#18181B] transition hover:border-[#D32F2F] hover:text-[#D32F2F] disabled:opacity-60"
                    >
                      <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
                      {loadingDocId === doc.id ? 'Generating...' : 'View Document'}
                    </button>
                    {isAdmin && (
                      <>
                        <button
                          type="button"
                          disabled={isMutating}
                          onClick={() => openDocumentModal(doc, 'VERIFY')}
                          data-testid={`doc-verify-btn-${doc.id}`}
                          className="inline-flex items-center gap-1.5 rounded-lg bg-emerald-600 px-3 py-1.5 text-xs font-semibold text-white transition hover:bg-emerald-700 disabled:opacity-60"
                        >
                          <FileCheck2 className="h-3.5 w-3.5" aria-hidden="true" />
                          Verify
                        </button>
                        <button
                          type="button"
                          disabled={isMutating}
                          onClick={() => openDocumentModal(doc, 'REQUEST_RESUBMISSION')}
                          data-testid={`doc-resubmit-btn-${doc.id}`}
                          className="inline-flex items-center gap-1.5 rounded-lg border border-orange-200 bg-orange-50 px-3 py-1.5 text-xs font-semibold text-orange-800 transition hover:bg-orange-100 disabled:opacity-60"
                        >
                          <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
                          Request Resubmission
                        </button>
                        <button
                          type="button"
                          disabled={isMutating}
                          onClick={() => openDocumentModal(doc, 'REJECT')}
                          data-testid={`doc-reject-btn-${doc.id}`}
                          className="inline-flex items-center gap-1.5 rounded-lg border border-red-200 bg-[#FFEBEE] px-3 py-1.5 text-xs font-semibold text-[#B71C1C] transition hover:bg-red-100 disabled:opacity-60"
                        >
                          <FileX2 className="h-3.5 w-3.5" aria-hidden="true" />
                          Reject
                        </button>
                      </>
                    )}
                  </div>
                </div>
              </div>
            ))}
          </div>
        )}
      </section>

      {/* SECTION E: Chronological Approval & Document Audit Timeline */}
      <section
        className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs"
        aria-labelledby="section-e-heading"
        data-testid="approval-history-section"
      >
        <div className="flex items-center gap-2 border-b border-[#E4E4E7] pb-3">
          <History className="h-4 w-4 text-[#D32F2F]" aria-hidden="true" />
          <h3 id="section-e-heading" className="text-sm font-bold uppercase tracking-wide text-[#18181B]">
            Section E • Approval &amp; Verification Audit Trail
          </h3>
        </div>

        <div className="mt-4 grid grid-cols-1 gap-6 lg:grid-cols-2">
          {/* Property Status History */}
          <div>
            <h4 className="text-xs font-bold uppercase tracking-wider text-[#52525B]">
              Property Approval History ({approvalHistory.length})
            </h4>
            {approvalHistory.length === 0 ? (
              <p className="mt-2 text-xs italic text-[#71717A]">
                No approval transitions recorded yet.
              </p>
            ) : (
              <ol className="mt-3 space-y-3 border-l-2 border-[#E4E4E7] pl-4">
                {approvalHistory.map((entry) => (
                  <li key={entry.id} className="relative text-xs">
                    <span className="absolute -left-[21px] top-1 h-2.5 w-2.5 rounded-full bg-[#D32F2F]" />
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-bold text-[#18181B]">
                        {entry.actionType.replace(/_/g, ' ')}
                      </span>
                      <span className="text-[#71717A]">
                        {entry.previousStatus} → {entry.newStatus}
                      </span>
                    </div>
                    <p className="mt-0.5 text-[#3F3F46]">{entry.decisionNote}</p>
                    <p className="mt-0.5 text-[11px] text-[#71717A]">
                      {entry.adminEmail ? `Admin: ${entry.adminEmail}` : 'System / Owner'} •{' '}
                      {formatAdminDateTime(entry.createdAt)}
                    </p>
                  </li>
                ))}
              </ol>
            )}
          </div>

          {/* Document Verification History */}
          <div>
            <h4 className="text-xs font-bold uppercase tracking-wider text-[#52525B]">
              Document Verification Log ({documentHistory.length})
            </h4>
            {documentHistory.length === 0 ? (
              <p className="mt-2 text-xs italic text-[#71717A]">
                No document verification actions recorded yet.
              </p>
            ) : (
              <ol className="mt-3 space-y-3 border-l-2 border-[#E4E4E7] pl-4">
                {documentHistory.map((entry) => (
                  <li key={entry.id} className="relative text-xs">
                    <span className="absolute -left-[21px] top-1 h-2.5 w-2.5 rounded-full bg-emerald-600" />
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono font-bold text-[#18181B]">
                        DOC-{entry.documentId}
                      </span>
                      <span className="text-[#71717A]">
                        {entry.previousStatus} → {entry.newStatus}
                      </span>
                    </div>
                    {entry.reason && (
                      <p className="mt-0.5 text-[#B71C1C]">Reason: {entry.reason}</p>
                    )}
                    {entry.remarks && (
                      <p className="mt-0.5 text-[#3F3F46]">Remarks: {entry.remarks}</p>
                    )}
                    <p className="mt-0.5 text-[11px] text-[#71717A]">
                      Admin: {entry.adminEmail} • {formatAdminDateTime(entry.createdAt)} •{' '}
                      <span className="font-mono">{formatExactUtc(entry.createdAt)}</span>
                    </p>
                  </li>
                ))}
              </ol>
            )}
          </div>
        </div>

        {/* GPS Geofence Verification Telemetry */}
        <div
          className="mt-6 border-t border-[#E4E4E7] pt-5"
          data-testid="gps-verification-section"
        >
          <div className="flex items-center gap-2">
            <Compass className="h-4 w-4 text-[#D32F2F]" aria-hidden="true" />
            <h4 className="text-xs font-bold uppercase tracking-wider text-[#52525B]">
              GPS Geofence Verification Telemetry ({gpsLogs.length})
            </h4>
          </div>
          {gpsLogs.length === 0 ? (
            <p className="mt-2 text-xs italic text-[#71717A]">
              No on-site GPS geofence verification scans recorded for this listing yet.
            </p>
          ) : (
            <div className="mt-3 overflow-x-auto">
              <table className="w-full min-w-[680px] border-collapse text-left text-xs">
                <thead>
                  <tr className="border-b border-[#E4E4E7] bg-[#F8F9FA] text-[11px] font-bold uppercase text-[#52525B]">
                    <th className="px-3 py-2">Result</th>
                    <th className="px-3 py-2">Distance / Radius</th>
                    <th className="px-3 py-2">Accuracy</th>
                    <th className="px-3 py-2">Mock GPS Check</th>
                    <th className="px-3 py-2">Device Coordinates</th>
                    <th className="px-3 py-2">Exact UTC Timestamp</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E4E4E7]">
                  {gpsLogs.map((log) => (
                    <tr key={log.id}>
                      <td className="px-3 py-2 font-semibold">
                        <span
                          className={`inline-flex rounded-full px-2 py-0.5 text-[11px] font-bold ${
                            log.result === 'VERIFIED' || log.result === 'PASSED'
                              ? 'bg-emerald-50 text-emerald-700'
                              : 'bg-[#FFEBEE] text-[#B71C1C]'
                          }`}
                        >
                          {log.result}
                        </span>
                      </td>
                      <td className="px-3 py-2 tabular-nums text-[#18181B]">
                        {log.distanceMeters != null ? `${log.distanceMeters.toFixed(1)}m` : '—'} / {log.geofenceRadiusMeters}m
                      </td>
                      <td className="px-3 py-2 tabular-nums text-[#3F3F46]">
                        {log.accuracyMeters != null ? `±${log.accuracyMeters.toFixed(1)}m` : '—'}
                      </td>
                      <td className="px-3 py-2">
                        {log.mockDetected ? (
                          <span className="font-bold text-[#B71C1C]">Mock Detected</span>
                        ) : (
                          <span className="text-emerald-700">Authentic</span>
                        )}
                      </td>
                      <td className="px-3 py-2 font-mono text-[11px] text-[#52525B]">
                        {log.capturedLat != null && log.capturedLng != null
                          ? `${log.capturedLat.toFixed(5)}, ${log.capturedLng.toFixed(5)}`
                          : '—'}
                      </td>
                      <td className="px-3 py-2 font-mono text-[11px] text-[#52525B]">
                        {formatExactUtc(log.createdAt)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </section>

      {/* Property Decision Confirmation / Mandatory Reason Modal */}
      {propertyModal && (
        <div
          role="dialog"
          aria-modal="true"
          aria-labelledby="property-decision-modal-title"
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4"
        >
          <div className="max-h-[90vh] w-full max-w-lg overflow-y-auto rounded-2xl border border-[#E4E4E7] bg-white p-6 shadow-xl">
            <div className="flex items-start justify-between gap-3">
              <div>
                <h3
                  id="property-decision-modal-title"
                  className="text-lg font-bold text-[#18181B]"
                >
                  {propertyModal === 'APPROVE'
                    ? 'Confirm Property Approval'
                    : propertyModal === 'REJECT'
                      ? 'Reject Property Submission'
                      : propertyModal === 'REQUEST_CHANGES'
                        ? 'Request Changes from Owner'
                        : propertyModal === 'SUSPEND'
                          ? 'Suspend Property Listing'
                          : propertyModal === 'REACTIVATE'
                            ? 'Reactivate Property to Approval Queue'
                            : 'Archive (Soft-Delete) Property'}
                </h3>
                <p className="mt-1 text-xs text-[#52525B]">
                  {propertyModal === 'APPROVE'
                    ? 'Approving publishes this listing to the OUTBROKER customer app and records your decision in the immutable audit trail.'
                    : propertyModal === 'REJECT'
                      ? 'Provide a mandatory rejection reason. The listing will remain hidden from customers.'
                      : propertyModal === 'REQUEST_CHANGES'
                        ? 'Provide mandatory remarks explaining what details or documents the owner must update before resubmission.'
                        : propertyModal === 'SUSPEND'
                          ? 'Suspending immediately removes this listing from customer search while keeping its full verification history intact.'
                          : propertyModal === 'REACTIVATE'
                            ? 'Reactivating returns this listing to PENDING_APPROVAL so it can undergo a fresh verification review.'
                            : 'Tombstones this property as DELETED and removes it from active marketplace and queues. Approval history, document verification logs, GPS telemetry, and admin activity logs are immutably preserved.'}
                </p>
              </div>
              <button
                type="button"
                aria-label="Close modal"
                onClick={() => setPropertyModal(null)}
                className="rounded-lg p-1 text-[#71717A] hover:bg-[#F4F4F5] hover:text-[#18181B]"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <div className="mt-4">
              <label
                htmlFor="property-decision-note"
                className="block text-xs font-semibold text-[#18181B]"
              >
                {propertyModal === 'APPROVE' || propertyModal === 'REACTIVATE'
                  ? 'Administrator Note (Optional)'
                  : 'Reason / Audit Note (Mandatory)'}
              </label>
              <textarea
                id="property-decision-note"
                rows={4}
                value={propertyNote}
                onChange={(e) => setPropertyNote(e.target.value)}
                data-testid="property-decision-note-input"
                placeholder={
                  propertyModal === 'APPROVE'
                    ? 'e.g., Ownership deed and GPS coordinates verified.'
                    : propertyModal === 'REACTIVATE'
                      ? 'e.g., Owner resolved policy concern; returning to verification queue.'
                      : 'Enter clear, actionable audit reason (minimum 5 characters)...'
                }
                className="mt-1.5 w-full rounded-lg border border-[#E4E4E7] p-3 text-sm text-[#18181B] focus:border-[#D32F2F] focus:outline-none focus:ring-2 focus:ring-[#D32F2F]/15"
              />
            </div>

            {propertyModalError && (
              <p
                role="alert"
                data-testid="property-decision-modal-error"
                className="mt-2 text-xs font-semibold text-[#D32F2F]"
              >
                {propertyModalError}
              </p>
            )}

            <div className="mt-5 flex justify-end gap-2.5">
              <button
                type="button"
                disabled={isMutating}
                onClick={() => setPropertyModal(null)}
                className="rounded-lg border border-[#E4E4E7] bg-white px-4 py-2 text-xs font-semibold text-[#18181B] hover:bg-[#F8F9FA]"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={isMutating}
                onClick={() => void submitPropertyDecision()}
                data-testid="confirm-property-decision-btn"
                className={`rounded-lg px-4 py-2 text-xs font-semibold text-white transition disabled:opacity-60 ${
                  propertyModal === 'APPROVE'
                    ? 'bg-emerald-600 hover:bg-emerald-700'
                    : propertyModal === 'REACTIVATE'
                      ? 'bg-blue-600 hover:bg-blue-700'
                      : propertyModal === 'REQUEST_CHANGES'
                        ? 'bg-orange-600 hover:bg-orange-700'
                        : 'bg-[#D32F2F] hover:bg-[#B71C1C]'
                }`}
              >
                {isMutating
                  ? 'Saving...'
                  : propertyModal === 'APPROVE'
                    ? 'Confirm Approval'
                    : propertyModal === 'REJECT'
                      ? 'Confirm Rejection'
                      : propertyModal === 'REQUEST_CHANGES'
                        ? 'Send Change Request'
                        : propertyModal === 'SUSPEND'
                          ? 'Confirm Suspension'
                          : propertyModal === 'REACTIVATE'
                            ? 'Confirm Reactivation'
                            : 'Confirm Soft-Delete'}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Document Verification Modal */}
      {docModal && (
        <div
          role="dialog"
          aria-modal="true"
          aria-labelledby="document-decision-modal-title"
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4"
        >
          <div className="max-h-[90vh] w-full max-w-lg overflow-y-auto rounded-2xl border border-[#E4E4E7] bg-white p-6 shadow-xl">
            <div className="flex items-start justify-between gap-3">
              <div>
                <h3
                  id="document-decision-modal-title"
                  className="text-lg font-bold text-[#18181B]"
                >
                  {docModal.action === 'VERIFY'
                    ? 'Verify Ownership Document'
                    : docModal.action === 'REJECT'
                      ? 'Reject Document'
                      : 'Request Document Resubmission'}
                </h3>
                <p className="mt-1 text-xs text-[#52525B]">
                  DOC-{docModal.doc.id} • {docModal.doc.fileName}
                </p>
              </div>
              <button
                type="button"
                aria-label="Close document modal"
                onClick={() => setDocModal(null)}
                className="rounded-lg p-1 text-[#71717A] hover:bg-[#F4F4F5] hover:text-[#18181B]"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            {docModal.action !== 'VERIFY' && (
              <div className="mt-4">
                <label
                  htmlFor="doc-decision-reason"
                  className="block text-xs font-semibold text-[#18181B]"
                >
                  Reason (Mandatory)
                </label>
                <textarea
                  id="doc-decision-reason"
                  rows={3}
                  value={docReason}
                  onChange={(e) => setDocReason(e.target.value)}
                  data-testid="doc-reason-input"
                  placeholder="Explain why the document is rejected or needs resubmission..."
                  className="mt-1.5 w-full rounded-lg border border-[#E4E4E7] p-3 text-sm text-[#18181B] focus:border-[#D32F2F] focus:outline-none"
                />
              </div>
            )}

            <div className="mt-3">
              <label
                htmlFor="doc-decision-remarks"
                className="block text-xs font-semibold text-[#18181B]"
              >
                Internal Admin Remarks (Optional)
              </label>
              <input
                id="doc-decision-remarks"
                type="text"
                value={docRemarks}
                onChange={(e) => setDocRemarks(e.target.value)}
                data-testid="doc-remarks-input"
                placeholder="Optional audit note..."
                className="mt-1.5 w-full rounded-lg border border-[#E4E4E7] px-3 py-2 text-sm text-[#18181B] focus:border-[#D32F2F] focus:outline-none"
              />
            </div>

            {docModalError && (
              <p
                role="alert"
                data-testid="doc-modal-error"
                className="mt-2 text-xs font-semibold text-[#D32F2F]"
              >
                {docModalError}
              </p>
            )}

            <div className="mt-5 flex justify-end gap-2.5">
              <button
                type="button"
                disabled={isMutating}
                onClick={() => setDocModal(null)}
                className="rounded-lg border border-[#E4E4E7] bg-white px-4 py-2 text-xs font-semibold text-[#18181B]"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={isMutating}
                onClick={() => void submitDocumentDecision()}
                data-testid="confirm-doc-decision-btn"
                className={`rounded-lg px-4 py-2 text-xs font-semibold text-white transition disabled:opacity-60 ${
                  docModal.action === 'VERIFY'
                    ? 'bg-emerald-600 hover:bg-emerald-700'
                    : docModal.action === 'REJECT'
                      ? 'bg-[#D32F2F] hover:bg-[#B71C1C]'
                      : 'bg-orange-600 hover:bg-orange-700'
                }`}
              >
                {isMutating ? 'Saving...' : 'Confirm Document Action'}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Signed Private Document Access Modal */}
      {signedPreview && (
        <div
          role="dialog"
          aria-modal="true"
          aria-labelledby="signed-preview-title"
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4"
        >
          <div className="max-h-[90vh] w-full max-w-2xl overflow-y-auto rounded-2xl border border-[#E4E4E7] bg-white p-6 shadow-xl">
            <div className="flex items-start justify-between gap-3 border-b border-[#E4E4E7] pb-3">
              <div>
                <h3 id="signed-preview-title" className="text-base font-bold text-[#18181B]">
                  Signed Document Preview • {signedPreview.fileName}
                </h3>
                <p className="text-xs text-[#52525B]">
                  {signedPreview.mimeType} • Short-lived link expires at{' '}
                  {formatAdminDateTime(signedPreview.expiresAt)}
                </p>
              </div>
              <button
                type="button"
                aria-label="Close document preview"
                onClick={() => setSignedPreview(null)}
                className="rounded-lg p-1 text-[#71717A] hover:bg-[#F4F4F5]"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <div className="mt-4">
              {isSafePreviewUrl(signedPreview.accessUrl) ? (
                signedPreview.mimeType.startsWith('image/') ? (
                  <img
                    src={signedPreview.accessUrl}
                    alt={signedPreview.fileName}
                    className="max-h-[420px] w-full rounded-xl border border-[#E4E4E7] object-contain bg-[#F8F9FA]"
                  />
                ) : (
                  <div className="rounded-xl border border-[#E4E4E7] bg-[#F8F9FA] p-5 text-center">
                    <FileText className="mx-auto h-10 w-10 text-[#D32F2F]" aria-hidden="true" />
                    <p className="mt-2 text-sm font-semibold text-[#18181B]">
                      {signedPreview.fileName}
                    </p>
                    <p className="mt-1 text-xs text-[#52525B]">
                      Open the time-limited signed document URL in a secure browser tab to inspect or download.
                    </p>
                  </div>
                )
              ) : (
                <p className="text-sm text-[#B71C1C]">
                  Blocked unsafe document URL protocol.
                </p>
              )}
            </div>

            <div className="mt-5 flex justify-end gap-2.5">
              <button
                type="button"
                onClick={() => setSignedPreview(null)}
                className="rounded-lg border border-[#E4E4E7] bg-white px-4 py-2 text-xs font-semibold text-[#18181B]"
              >
                Close
              </button>
              {isSafePreviewUrl(signedPreview.accessUrl) && (
                <a
                  href={signedPreview.accessUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                  data-testid="signed-doc-open-link"
                  className="inline-flex items-center gap-1.5 rounded-lg bg-[#D32F2F] px-4 py-2 text-xs font-semibold text-white hover:bg-[#B71C1C]"
                >
                  <ExternalLink className="h-3.5 w-3.5" />
                  Open Signed File
                </a>
              )}
            </div>
          </div>
        </div>
      )}

      {/* House Photo / Live Verification Lightbox Modal */}
      {lightboxImage && (
        <div
          role="dialog"
          aria-modal="true"
          aria-label={lightboxImage.label}
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4"
          onClick={() => setLightboxImage(null)}
        >
          <div
            className="max-h-[90vh] w-full max-w-3xl overflow-hidden rounded-2xl bg-white shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between border-b border-[#E4E4E7] px-5 py-3">
              <h3 className="text-sm font-bold text-[#18181B]">{lightboxImage.label}</h3>
              <button
                type="button"
                aria-label="Close photo preview"
                onClick={() => setLightboxImage(null)}
                className="rounded-lg p-1 text-[#71717A] hover:bg-[#F4F4F5]"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
            <div className="bg-[#18181B] p-4">
              <img
                src={lightboxImage.url}
                alt={lightboxImage.label}
                className="mx-auto max-h-[72vh] w-auto rounded-lg object-contain"
              />
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
