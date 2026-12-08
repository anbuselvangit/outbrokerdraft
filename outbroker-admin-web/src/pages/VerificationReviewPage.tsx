import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  AlertTriangle,
  Camera,
  CheckCircle2,
  Clock,
  ExternalLink,
  History,
  Info,
  MapPin,
  RefreshCw,
  ShieldAlert,
  ShieldCheck,
  XCircle,
} from 'lucide-react';
import { VerificationGeofenceMap } from '../components/VerificationGeofenceMap';
import { useAdminAuth } from '../context/AdminAuthContext';
import { useActiveOperationGuard } from '../context/AdminOperationGuardContext';
import {
  approveVerificationSubmission,
  fetchPrivateVerificationPhotoBlobUrl,
  getVerificationSubmission,
  listVerificationSubmissions,
  rejectVerificationSubmission,
} from '../services/adminVerificationApi';
import type {
  AdminVerificationSubmission,
  VerificationStatusFilter,
} from '../types/admin';

interface VerificationReviewPageProps {
  onOpenPropertyReview?: (propertyId: number) => void;
  onActionCompleted?: () => void;
  refreshSignal?: number;
}

const STATUS_TABS: Array<{ id: VerificationStatusFilter; label: string }> = [
  { id: 'PENDING_ADMIN_REVIEW', label: 'Pending Review' },
  { id: 'APPROVED', label: 'Approved' },
  { id: 'REJECTED', label: 'Rejected' },
  { id: 'ALL', label: 'All' },
];

function formatTimestamp(iso?: string | null): string {
  if (!iso) return '—';
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  return date.toLocaleString();
}

function statusPillClasses(status: string): string {
  switch (status) {
    case 'APPROVED':
      return 'bg-emerald-50 text-emerald-700 border-emerald-200';
    case 'REJECTED':
      return 'bg-red-50 text-red-700 border-red-200';
    case 'PENDING_ADMIN_REVIEW':
    default:
      return 'bg-amber-50 text-amber-800 border-amber-200';
  }
}

export function VerificationReviewPage({
  onOpenPropertyReview,
  onActionCompleted,
  refreshSignal = 0,
}: VerificationReviewPageProps) {
  const { accessToken, isAdmin, isModerator, hasPermission } = useAdminAuth();

  // Strict single-admin UI gate: only the server-confirmed ADMIN role sees approve/reject controls.
  const isStrictAdmin = isAdmin;
  const canOpenPropertyDossier = isAdmin || hasPermission('PROPERTY_LISTINGS', 'READ');

  const [statusFilter, setStatusFilter] = useState<VerificationStatusFilter>('PENDING_ADMIN_REVIEW');
  const [submissions, setSubmissions] = useState<AdminVerificationSubmission[]>([]);
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [selectedDetail, setSelectedDetail] = useState<AdminVerificationSubmission | null>(null);
  const [loadingList, setLoadingList] = useState(true);
  const [loadingDetail, setLoadingDetail] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  // Authenticated private photo blob state
  const [photoBlobUrl, setPhotoBlobUrl] = useState<string | null>(null);
  const [photoLoading, setPhotoLoading] = useState(false);
  const [photoError, setPhotoError] = useState<string | null>(null);
  const activeBlobUrlRef = useRef<string | null>(null);

  // Decision form state
  const [decisionNote, setDecisionNote] = useState('');
  const [submittingDecision, setSubmittingDecision] = useState(false);
  useActiveOperationGuard(
    submittingDecision || decisionNote.trim().length > 0,
    'Live photo verification review'
  );
  const [actionFeedback, setActionFeedback] = useState<{
    type: 'success' | 'error';
    text: string;
  } | null>(null);

  const revokeActiveBlobUrl = useCallback(() => {
    if (activeBlobUrlRef.current) {
      URL.revokeObjectURL(activeBlobUrlRef.current);
      activeBlobUrlRef.current = null;
    }
    setPhotoBlobUrl(null);
  }, []);

  const loadList = useCallback(async () => {
    if (!accessToken) return;
    setLoadingList(true);
    setErrorMessage(null);
    try {
      const items = await listVerificationSubmissions(accessToken, statusFilter);
      setSubmissions(items);
      setSelectedId((prev) => {
        if (prev && items.some((item) => item.id === prev)) {
          return prev;
        }
        return items.length > 0 ? items[0].id : null;
      });
    } catch (err) {
      setErrorMessage(
        err instanceof Error ? err.message : 'Unable to load live photo verification submissions.'
      );
      setSubmissions([]);
      setSelectedId(null);
    } finally {
      setLoadingList(false);
    }
  }, [accessToken, statusFilter]);

  useEffect(() => {
    void loadList();
  }, [loadList, refreshSignal]);

  // Load detail + authenticated private JPEG photo stream whenever selection changes
  useEffect(() => {
    if (!accessToken || selectedId === null) {
      setSelectedDetail(null);
      revokeActiveBlobUrl();
      return;
    }

    const controller = new AbortController();
    let cancelled = false;

    setLoadingDetail(true);
    setPhotoLoading(true);
    setPhotoError(null);
    setActionFeedback(null);
    revokeActiveBlobUrl();

    void (async () => {
      try {
        const detail = await getVerificationSubmission(accessToken, selectedId);
        if (!cancelled) {
          setSelectedDetail(detail);
        }
      } catch (err) {
        if (!cancelled) {
          setErrorMessage(
            err instanceof Error ? err.message : 'Failed to load submission details.'
          );
          setSelectedDetail(null);
        }
      } finally {
        if (!cancelled) {
          setLoadingDetail(false);
        }
      }

      try {
        const objectUrl = await fetchPrivateVerificationPhotoBlobUrl(
          accessToken,
          selectedId,
          controller.signal
        );
        if (cancelled) {
          URL.revokeObjectURL(objectUrl);
        } else {
          activeBlobUrlRef.current = objectUrl;
          setPhotoBlobUrl(objectUrl);
        }
      } catch (err) {
        if (!cancelled && !(err instanceof DOMException && err.name === 'AbortError')) {
          setPhotoError(
            err instanceof Error ? err.message : 'Unable to stream private verification photo.'
          );
        }
      } finally {
        if (!cancelled) {
          setPhotoLoading(false);
        }
      }
    })();

    return () => {
      cancelled = true;
      controller.abort();
      revokeActiveBlobUrl();
    };
  }, [accessToken, selectedId, revokeActiveBlobUrl]);

  const activeSubmission = useMemo(() => {
    if (selectedDetail && selectedDetail.id === selectedId) return selectedDetail;
    return submissions.find((item) => item.id === selectedId) ?? null;
  }, [selectedDetail, selectedId, submissions]);

  const handleApprove = async () => {
    if (!accessToken || !activeSubmission || !isStrictAdmin) return;
    setSubmittingDecision(true);
    setActionFeedback(null);
    try {
      const updated = await approveVerificationSubmission(
        accessToken,
        activeSubmission.id,
        decisionNote
      );
      setSelectedDetail(updated);
      setDecisionNote('');
      setActionFeedback({
        type: 'success',
        text: `Verification #${updated.id} approved. Property #${updated.propertyId} is now marked location-verified.`,
      });
      onActionCompleted?.();
      await loadList();
    } catch (err) {
      setActionFeedback({
        type: 'error',
        text: err instanceof Error ? err.message : 'Failed to approve verification submission.',
      });
    } finally {
      setSubmittingDecision(false);
    }
  };

  const handleReject = async () => {
    if (!accessToken || !activeSubmission || !isStrictAdmin) return;
    const trimmed = decisionNote.trim();
    if (trimmed.length < 5) {
      setActionFeedback({
        type: 'error',
        text: 'Please provide a clear rejection reason (at least 5 characters) so the owner knows why to recapture.',
      });
      return;
    }
    setSubmittingDecision(true);
    setActionFeedback(null);
    try {
      const updated = await rejectVerificationSubmission(
        accessToken,
        activeSubmission.id,
        trimmed
      );
      setSelectedDetail(updated);
      setDecisionNote('');
      setActionFeedback({
        type: 'success',
        text: `Verification #${updated.id} rejected. Owner has been notified to recapture a live photo.`,
      });
      onActionCompleted?.();
      await loadList();
    } catch (err) {
      setActionFeedback({
        type: 'error',
        text: err instanceof Error ? err.message : 'Failed to reject verification submission.',
      });
    } finally {
      setSubmittingDecision(false);
    }
  };

  return (
    <div className="space-y-5" data-testid="verification-review-page">
      {/* Header + Filter Controls */}
      <div className="rounded-2xl border border-[#E4E4E7] bg-white p-4 sm:p-5">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex items-center gap-2">
              <Camera className="h-5 w-5 text-[#D32F2F]" aria-hidden="true" />
              <h2 className="text-lg font-bold text-[#18181B]">
                Live Photo &amp; GPS Verification Review
              </h2>
            </div>
            <p className="mt-1 text-sm text-[#52525B]">
              Inspect authenticated private CameraX captures, geofence maps, server-verified distances, and audit history before granting location verification.
            </p>
          </div>
          <button
            type="button"
            onClick={() => void loadList()}
            disabled={loadingList}
            data-testid="refresh-verifications-button"
            className="inline-flex min-h-[42px] items-center justify-center gap-2 rounded-lg border border-[#E4E4E7] bg-white px-3.5 py-2 text-xs font-semibold text-[#18181B] hover:border-[#D32F2F] hover:text-[#D32F2F] disabled:opacity-60"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${loadingList ? 'animate-spin' : ''}`} />
            Refresh
          </button>
        </div>

        {/* Status filter pills */}
        <div className="mt-4 flex flex-wrap gap-2" role="tablist" aria-label="Verification status filters">
          {STATUS_TABS.map((tab) => {
            const active = statusFilter === tab.id;
            return (
              <button
                key={tab.id}
                type="button"
                role="tab"
                aria-selected={active}
                data-testid={`verification-filter-${tab.id}`}
                onClick={() => setStatusFilter(tab.id)}
                className={`min-h-[38px] rounded-full px-3.5 py-1.5 text-xs font-semibold transition ${
                  active
                    ? 'bg-[#D32F2F] text-white'
                    : 'border border-[#E4E4E7] bg-[#F8F9FA] text-[#3F3F46] hover:bg-[#F4F4F5]'
                }`}
              >
                {tab.label}
              </button>
            );
          })}
        </div>
      </div>

      {errorMessage && (
        <div
          role="alert"
          className="flex items-start gap-2.5 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800"
        >
          <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
          <span>{errorMessage}</span>
        </div>
      )}

      {/* Honest GPS Accuracy Disclaimer */}
      <div className="flex items-start gap-2.5 rounded-xl border border-blue-200 bg-blue-50/70 px-4 py-3 text-xs text-blue-900">
        <Info className="mt-0.5 h-4 w-4 shrink-0 text-blue-700" aria-hidden="true" />
        <p>
          <strong>GPS Accuracy Notice:</strong> Consumer smartphone GPS coordinates are estimates and can drift due to buildings, weather, or multipath reflection. Always cross-check the captured photo against the registered property address and geofence map before approving.
        </p>
      </div>

      {/* Main Master-Detail Workspace */}
      <div className="grid grid-cols-1 gap-5 lg:grid-cols-12">
        {/* Left List Column */}
        <div className="lg:col-span-4 space-y-2.5">
          <div className="rounded-2xl border border-[#E4E4E7] bg-white p-3">
            <p className="px-2 pb-2 text-xs font-semibold uppercase tracking-wider text-[#71717A]">
              Submissions ({submissions.length})
            </p>
            {loadingList ? (
              <div className="py-10 text-center text-sm text-[#71717A]">
                Loading verification queue...
              </div>
            ) : submissions.length === 0 ? (
              <div
                className="py-10 text-center text-sm text-[#71717A]"
                data-testid="verification-empty-list"
              >
                No verification submissions found for this filter.
              </div>
            ) : (
              <ul className="space-y-2">
                {submissions.map((item) => {
                  const selected = item.id === selectedId;
                  return (
                    <li key={item.id}>
                      <button
                        type="button"
                        onClick={() => setSelectedId(item.id)}
                        data-testid={`verification-row-${item.id}`}
                        className={`w-full rounded-xl border p-3 text-left transition ${
                          selected
                            ? 'border-[#D32F2F] bg-[#FFF5F5]'
                            : 'border-[#E4E4E7] bg-white hover:bg-[#FAFAFA]'
                        }`}
                      >
                        <div className="flex items-start justify-between gap-2">
                          <p className="font-semibold text-sm text-[#18181B] line-clamp-1">
                            {item.propertyTitle}
                          </p>
                          <span
                            className={`shrink-0 rounded-full border px-2 py-0.5 text-[10px] font-bold ${statusPillClasses(item.status)}`}
                          >
                            {item.status.replace(/_/g, ' ')}
                          </span>
                        </div>
                        <p className="mt-1 text-xs text-[#52525B] line-clamp-1">
                          {item.locality}, {item.city} · Owner: {item.submitterName}
                        </p>
                        <div className="mt-2 flex flex-wrap items-center gap-3 text-[11px] font-medium text-[#3F3F46]">
                          <span className="inline-flex items-center gap-1">
                            <MapPin className="h-3 w-3 text-[#D32F2F]" aria-hidden="true" />
                            {item.distanceMeters.toFixed(1)} m / {item.geofenceRadiusMeters.toFixed(0)} m
                          </span>
                          <span>±{item.accuracyMeters.toFixed(1)} m</span>
                          <span className="inline-flex items-center gap-1 text-[#71717A]">
                            <Clock className="h-3 w-3" aria-hidden="true" />
                            {formatTimestamp(item.capturedAt)}
                          </span>
                        </div>
                      </button>
                    </li>
                  );
                })}
              </ul>
            )}
          </div>
        </div>

        {/* Right Detail Inspection Column */}
        <div className="lg:col-span-8">
          {!activeSubmission ? (
            <div className="rounded-2xl border border-[#E4E4E7] bg-white p-10 text-center text-sm text-[#71717A]">
              Select a verification submission to inspect its private photo, geofence map, and audit history.
            </div>
          ) : (
            <div className="space-y-5 rounded-2xl border border-[#E4E4E7] bg-white p-4 sm:p-6">
              {/* Submission Header */}
              <div className="flex flex-col gap-3 border-b border-[#E4E4E7] pb-4 sm:flex-row sm:items-start sm:justify-between">
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="text-xs font-bold text-[#71717A]">
                      Submission #{activeSubmission.id} · Property #{activeSubmission.propertyId}
                    </span>
                    <span
                      data-testid="verification-detail-status"
                      className={`rounded-full border px-2.5 py-0.5 text-[11px] font-bold ${statusPillClasses(activeSubmission.status)}`}
                    >
                      {activeSubmission.status.replace(/_/g, ' ')}
                    </span>
                  </div>
                  <h3 className="mt-1 text-lg font-bold text-[#18181B]">
                    {activeSubmission.propertyTitle}
                  </h3>
                  <p className="text-xs text-[#52525B]">
                    {activeSubmission.propertyAddress}, {activeSubmission.locality}, {activeSubmission.city}
                  </p>
                  <p className="mt-1 text-xs text-[#52525B]">
                    Submitted by <strong>{activeSubmission.submitterName}</strong> ({activeSubmission.submitterEmail})
                  </p>
                </div>
                {onOpenPropertyReview && canOpenPropertyDossier && (
                  <button
                    type="button"
                    onClick={() => onOpenPropertyReview(activeSubmission.propertyId)}
                    className="inline-flex min-h-[38px] items-center gap-1.5 rounded-lg border border-[#E4E4E7] px-3 py-1.5 text-xs font-semibold text-[#18181B] hover:border-[#D32F2F] hover:text-[#D32F2F]"
                  >
                    <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
                    Open Property Dossier
                  </button>
                )}
              </div>

              {loadingDetail && (
                <p className="text-xs font-medium text-[#71717A]">Refreshing submission details...</p>
              )}

              {/* Private Photo + Leaflet Map Side-by-Side */}
              <div className="grid grid-cols-1 gap-5 xl:grid-cols-2">
                {/* Private Photo Panel */}
                <div className="space-y-2">
                  <div className="flex items-center justify-between">
                    <h4 className="text-xs font-bold uppercase tracking-wider text-[#52525B]">
                      Authenticated Private Capture (No Public URL)
                    </h4>
                    <span className="rounded bg-[#F4F4F5] px-2 py-0.5 text-[10px] font-semibold text-[#52525B]">
                      Cache-Control: no-store
                    </span>
                  </div>
                  <div className="flex h-64 w-full items-center justify-center overflow-hidden rounded-xl border border-[#E4E4E7] bg-[#18181B]">
                    {photoLoading ? (
                      <span className="text-xs font-medium text-white/80">
                        Streaming private JPEG...
                      </span>
                    ) : photoError ? (
                      <div className="p-4 text-center text-xs text-red-300" data-testid="private-photo-error">
                        <ShieldAlert className="mx-auto mb-1.5 h-5 w-5" aria-hidden="true" />
                        {photoError}
                      </div>
                    ) : photoBlobUrl ? (
                      <img
                        src={photoBlobUrl}
                        alt={`Live property verification photo for ${activeSubmission.propertyTitle}`}
                        data-testid="private-verification-photo"
                        className="h-full w-full object-contain"
                      />
                    ) : (
                      <span className="text-xs text-white/70">No photo available</span>
                    )}
                  </div>
                </div>

                {/* Leaflet Map Panel */}
                <div className="space-y-2">
                  <h4 className="text-xs font-bold uppercase tracking-wider text-[#52525B]">
                    Geofence Map (Registered vs Captured Pin)
                  </h4>
                  <VerificationGeofenceMap
                    registeredLat={activeSubmission.registeredLat}
                    registeredLng={activeSubmission.registeredLng}
                    capturedLat={activeSubmission.capturedLat}
                    capturedLng={activeSubmission.capturedLng}
                    geofenceRadiusMeters={activeSubmission.geofenceRadiusMeters}
                    distanceMeters={activeSubmission.distanceMeters}
                    accuracyMeters={activeSubmission.accuracyMeters}
                  />
                </div>
              </div>

              {/* Telemetry & Forensic Metadata Grid */}
              <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
                <div className="rounded-xl border border-[#E4E4E7] bg-[#FAFAFA] p-3">
                  <p className="text-[11px] font-semibold text-[#71717A]">Distance to Pin</p>
                  <p
                    className="mt-1 text-base font-bold text-[#18181B]"
                    data-testid="metric-distance"
                  >
                    {activeSubmission.distanceMeters.toFixed(1)} m
                  </p>
                  <p className="text-[11px] text-[#52525B]">
                    Limit: {activeSubmission.geofenceRadiusMeters.toFixed(0)} m
                  </p>
                </div>
                <div className="rounded-xl border border-[#E4E4E7] bg-[#FAFAFA] p-3">
                  <p className="text-[11px] font-semibold text-[#71717A]">Estimated Accuracy</p>
                  <p
                    className="mt-1 text-base font-bold text-[#18181B]"
                    data-testid="metric-accuracy"
                  >
                    ±{activeSubmission.accuracyMeters.toFixed(1)} m
                  </p>
                  <p className="text-[11px] text-[#52525B]">
                    Max: ±{activeSubmission.maxAccuracyMeters.toFixed(0)} m
                  </p>
                </div>
                <div className="rounded-xl border border-[#E4E4E7] bg-[#FAFAFA] p-3">
                  <p className="text-[11px] font-semibold text-[#71717A]">GPS Fix Captured</p>
                  <p className="mt-1 text-xs font-bold text-[#18181B]" data-testid="metric-captured-at">
                    {formatTimestamp(activeSubmission.capturedAt)}
                  </p>
                </div>
                <div className="rounded-xl border border-[#E4E4E7] bg-[#FAFAFA] p-3">
                  <p className="text-[11px] font-semibold text-[#71717A]">Server Received</p>
                  <p className="mt-1 text-xs font-bold text-[#18181B]" data-testid="metric-received-at">
                    {formatTimestamp(activeSubmission.receivedAt)}
                  </p>
                </div>
              </div>

              <div className="rounded-xl border border-[#E4E4E7] bg-[#F8F9FA] p-3 text-xs text-[#3F3F46] space-y-1">
                <p className="break-all">
                  <strong>SHA-256 Digest:</strong>{' '}
                  <span className="font-mono text-[11px]">{activeSubmission.sha256}</span>
                </p>
                <p className="break-all">
                  <strong>Single-Use Nonce:</strong>{' '}
                  <span className="font-mono text-[11px]">{activeSubmission.nonce}</span>
                </p>
                {activeSubmission.rejectionReason && (
                  <p className="text-red-700">
                    <strong>Rejection Reason:</strong> {activeSubmission.rejectionReason}
                  </p>
                )}
                {activeSubmission.reviewedByEmail && (
                  <p>
                    <strong>Reviewed By:</strong> {activeSubmission.reviewedByEmail} at{' '}
                    {formatTimestamp(activeSubmission.reviewedAt)}
                  </p>
                )}
              </div>

              {/* Action Feedback */}
              {actionFeedback && (
                <div
                  role="status"
                  className={`rounded-xl border p-3.5 text-sm font-medium ${
                    actionFeedback.type === 'success'
                      ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
                      : 'border-red-200 bg-red-50 text-red-800'
                  }`}
                >
                  {actionFeedback.text}
                </div>
              )}

              {/* Strict Single-Admin Approve / Reject Controls */}
              {activeSubmission.status === 'PENDING_ADMIN_REVIEW' && (
                isStrictAdmin ? (
                  <div
                    className="rounded-xl border border-[#E4E4E7] bg-[#FAFAFA] p-4 space-y-3"
                    data-testid="admin-verification-decision-panel"
                  >
                    <div className="flex items-center gap-2">
                      <ShieldCheck className="h-4 w-4 text-[#D32F2F]" aria-hidden="true" />
                      <h4 className="text-sm font-bold text-[#18181B]">
                        Administrator Verification Decision
                      </h4>
                    </div>
                    <label className="block text-xs font-semibold text-[#3F3F46]">
                      Review Note (optional for Approve, required min 5 chars for Reject)
                      <textarea
                        value={decisionNote}
                        onChange={(e) => setDecisionNote(e.target.value)}
                        rows={2}
                        data-testid="verification-decision-note"
                        placeholder="Enter verification remarks or clear recapture instructions..."
                        className="mt-1.5 w-full rounded-lg border border-[#D4D4D8] bg-white px-3 py-2 text-sm text-[#18181B] focus:border-[#D32F2F] focus:outline-none"
                      />
                    </label>
                    <div className="flex flex-wrap items-center gap-3">
                      <button
                        type="button"
                        onClick={() => void handleApprove()}
                        disabled={submittingDecision}
                        data-testid="approve-verification-button"
                        className="inline-flex min-h-[44px] items-center gap-2 rounded-lg bg-emerald-600 px-4 py-2 text-sm font-semibold text-white hover:bg-emerald-700 disabled:opacity-60"
                      >
                        <CheckCircle2 className="h-4 w-4" aria-hidden="true" />
                        {submittingDecision ? 'Processing...' : 'Approve Verification'}
                      </button>
                      <button
                        type="button"
                        onClick={() => void handleReject()}
                        disabled={submittingDecision}
                        data-testid="reject-verification-button"
                        className="inline-flex min-h-[44px] items-center gap-2 rounded-lg bg-[#D32F2F] px-4 py-2 text-sm font-semibold text-white hover:bg-[#B71C1C] disabled:opacity-60"
                      >
                        <XCircle className="h-4 w-4" aria-hidden="true" />
                        Reject &amp; Request Recapture
                      </button>
                    </div>
                  </div>
                ) : (
                  <div
                    className="flex items-start gap-2.5 rounded-xl border border-amber-200 bg-amber-50 p-4 text-xs text-amber-900"
                    data-testid="non-admin-readonly-notice"
                  >
                    <ShieldAlert className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
                    <span>
                      {isModerator ? 'Moderator Read-Only Inspection: ' : ''}
                      Approval and rejection actions are restricted strictly to the designated <strong>ADMIN</strong> account and cannot be delegated.
                    </span>
                  </div>
                )
              )}

              {/* Append-Only Audit History */}
              <div className="space-y-2.5 border-t border-[#E4E4E7] pt-4">
                <div className="flex items-center gap-2">
                  <History className="h-4 w-4 text-[#52525B]" aria-hidden="true" />
                  <h4 className="text-xs font-bold uppercase tracking-wider text-[#52525B]">
                    Append-Only Verification Audit History
                  </h4>
                </div>
                {activeSubmission.auditHistory && activeSubmission.auditHistory.length > 0 ? (
                  <ul className="space-y-2" data-testid="verification-audit-history">
                    {activeSubmission.auditHistory.map((entry) => (
                      <li
                        key={entry.id}
                        className="rounded-lg border border-[#E4E4E7] bg-[#FAFAFA] px-3 py-2 text-xs"
                      >
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <span className="font-bold text-[#18181B]">
                            {entry.action.replace(/_/g, ' ')}
                          </span>
                          <span className="text-[11px] text-[#71717A]">
                            {entry.actorRole} · {formatTimestamp(entry.createdAt)}
                          </span>
                        </div>
                        <p className="mt-0.5 text-[#52525B]">{entry.details}</p>
                      </li>
                    ))}
                  </ul>
                ) : (
                  <p className="text-xs text-[#71717A]">No audit entries recorded yet.</p>
                )}
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
