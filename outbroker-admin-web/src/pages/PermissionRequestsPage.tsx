import { useCallback, useEffect, useState } from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  Clock,
  Inbox,
  RefreshCw,
  ShieldCheck,
  X,
  XCircle,
} from 'lucide-react';
import { useAdminAuth } from '../context/AdminAuthContext';
import { useActiveOperationGuard } from '../context/AdminOperationGuardContext';
import { adminModeratorApi } from '../services/adminModeratorApi';
import type { PermissionOperation, PermissionRequestItem } from '../types/admin';

interface PermissionRequestsPageProps {
  refreshSignal?: number;
}

const STATUS_FILTERS = ['PENDING', 'ALL', 'APPROVED', 'REJECTED', 'REVOKED', 'EXPIRED', 'CANCELLED'] as const;
const OPERATIONS: PermissionOperation[] = ['READ', 'WRITE', 'CREATE', 'EDIT', 'MODIFY', 'DELETE'];

function statusBadge(status: string): string {
  switch (status) {
    case 'APPROVED':
      return 'bg-emerald-50 text-emerald-700 border-emerald-200';
    case 'REJECTED':
    case 'REVOKED':
      return 'bg-red-50 text-red-700 border-red-200';
    case 'EXPIRED':
    case 'CANCELLED':
      return 'bg-zinc-100 text-zinc-700 border-zinc-200';
    case 'PENDING':
    default:
      return 'bg-amber-50 text-amber-800 border-amber-200';
  }
}

function formatDateTime(iso?: string | null): string {
  if (!iso) return '—';
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? iso : d.toLocaleString();
}

export function PermissionRequestsPage({ refreshSignal = 0 }: PermissionRequestsPageProps) {
  const { accessToken, isAdmin } = useAdminAuth();
  const [statusFilter, setStatusFilter] = useState<string>('PENDING');
  const [requests, setRequests] = useState<PermissionRequestItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  // Review modal state
  const [activeRequest, setActiveRequest] = useState<PermissionRequestItem | null>(null);
  const [modalMode, setModalMode] = useState<'APPROVE' | 'REJECT'>('APPROVE');
  const [grantedOperation, setGrantedOperation] = useState<PermissionOperation>('WRITE');
  const [durationMode, setDurationMode] = useState<'TEMPORARY' | 'PERMANENT'>('TEMPORARY');
  const [durationHours, setDurationHours] = useState('24');
  const [decisionReason, setDecisionReason] = useState('');
  const [modalError, setModalError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  useActiveOperationGuard(activeRequest !== null || submitting, 'Permission request review');

  const loadRequests = useCallback(async () => {
    if (!accessToken || !isAdmin) return;
    setLoading(true);
    setError(null);
    try {
      const items = await adminModeratorApi.listAllPermissionRequests(accessToken, statusFilter);
      setRequests(items);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to load permission requests.');
    } finally {
      setLoading(false);
    }
  }, [accessToken, isAdmin, statusFilter]);

  useEffect(() => {
    void loadRequests();
  }, [loadRequests, refreshSignal]);

  if (!isAdmin) {
    return (
      <div
        role="alert"
        data-testid="permission-requests-admin-only"
        className="rounded-2xl border border-red-200 bg-red-50 p-6 text-sm text-red-800"
      >
        Permission request review is restricted exclusively to the single designated Administrator.
      </div>
    );
  }

  const openModal = (req: PermissionRequestItem, mode: 'APPROVE' | 'REJECT') => {
    setActiveRequest(req);
    setModalMode(mode);
    setGrantedOperation((req.requestedOperation as PermissionOperation) || 'WRITE');
    if (req.requestedDurationHours && req.requestedDurationHours > 0) {
      setDurationMode('TEMPORARY');
      setDurationHours(String(req.requestedDurationHours));
    } else {
      setDurationMode('PERMANENT');
      setDurationHours('24');
    }
    setDecisionReason('');
    setModalError(null);
  };

  const handleSubmitDecision = async () => {
    if (!accessToken || !activeRequest) return;
    setModalError(null);
    const trimmed = decisionReason.trim();
    if (modalMode === 'REJECT' && trimmed.length < 5) {
      setModalError('A rejection reason of at least 5 characters is mandatory.');
      return;
    }

    let parsedHours: number | null = null;
    if (modalMode === 'APPROVE' && durationMode === 'TEMPORARY') {
      const n = Number(durationHours);
      if (!Number.isFinite(n) || n < 1 || n > 720) {
        setModalError('Temporary duration must be between 1 and 720 hours.');
        return;
      }
      parsedHours = Math.round(n);
    }

    setSubmitting(true);
    setNotice(null);
    try {
      if (modalMode === 'APPROVE') {
        const updated = await adminModeratorApi.approvePermissionRequest(
          accessToken,
          activeRequest.id,
          {
            grantedOperation,
            durationHours: parsedHours,
            decisionReason: trimmed || `Approved ${grantedOperation} on ${activeRequest.moduleKey}.`,
          }
        );
        setNotice(
          `Approved request #${updated.id}: granted ${updated.approvedOperation} on ${updated.moduleDisplayName} to ${updated.moderatorEmail}${
            updated.expiresAt ? ` (expires ${formatDateTime(updated.expiresAt)})` : ' (permanent)'
          }.`
        );
      } else {
        const updated = await adminModeratorApi.rejectPermissionRequest(
          accessToken,
          activeRequest.id,
          trimmed
        );
        setNotice(`Rejected request #${updated.id} from ${updated.moderatorEmail}.`);
      }
      setActiveRequest(null);
      await loadRequests();
    } catch (err) {
      setModalError(err instanceof Error ? err.message : 'Unable to save decision.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="space-y-5" data-testid="permission-requests-page">
      <section className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <span className="inline-flex items-center gap-1.5 rounded-full bg-[#FFEBEE] px-2.5 py-0.5 text-xs font-bold uppercase tracking-wide text-[#D32F2F]">
              <Inbox className="h-3.5 w-3.5" aria-hidden="true" />
              ADMIN Approval Queue
            </span>
            <h2 className="mt-1 text-xl font-bold text-[#18181B]">Moderator Permission Requests</h2>
            <p className="text-xs text-[#52525B]">
              Review moderator requests for elevated module operations. No permission takes effect until explicitly approved by the Administrator.
            </p>
          </div>
          <button
            type="button"
            onClick={() => void loadRequests()}
            disabled={loading}
            className="inline-flex min-h-[40px] items-center gap-1.5 rounded-lg border border-[#E4E4E7] bg-white px-3.5 py-2 text-xs font-semibold text-[#18181B] hover:border-[#D32F2F]"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
            Refresh
          </button>
        </div>

        <div className="mt-4 flex flex-wrap gap-2">
          {STATUS_FILTERS.map((st) => (
            <button
              key={st}
              type="button"
              onClick={() => setStatusFilter(st)}
              data-testid={`perm-req-filter-${st}`}
              className={`rounded-full px-3 py-1.5 text-xs font-semibold transition ${
                statusFilter === st
                  ? 'bg-[#D32F2F] text-white'
                  : 'border border-[#E4E4E7] bg-[#F8F9FA] text-[#3F3F46] hover:bg-[#F4F4F5]'
              }`}
            >
              {st}
            </button>
          ))}
        </div>

        {notice && (
          <div
            role="status"
            data-testid="perm-requests-notice"
            className="mt-4 flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-2.5 text-xs font-medium text-emerald-800"
          >
            <CheckCircle2 className="h-4 w-4 shrink-0" />
            <span>{notice}</span>
          </div>
        )}
        {error && (
          <div
            role="alert"
            className="mt-4 flex items-center gap-2 rounded-xl border border-red-200 bg-[#FFEBEE] px-4 py-2.5 text-xs font-medium text-[#B71C1C]"
          >
            <AlertTriangle className="h-4 w-4 shrink-0" />
            <span>{error}</span>
          </div>
        )}
      </section>

      <section className="overflow-hidden rounded-2xl border border-[#E4E4E7] bg-white shadow-xs">
        {loading ? (
          <div className="py-12 text-center text-sm text-[#71717A]">
            Loading permission requests...
          </div>
        ) : requests.length === 0 ? (
          <div
            className="py-12 text-center text-sm text-[#71717A]"
            data-testid="perm-requests-empty"
          >
            No moderator permission requests found for status <strong>{statusFilter}</strong>.
          </div>
        ) : (
          <div className="divide-y divide-[#E4E4E7]" data-testid="perm-requests-list">
            {requests.map((req) => (
              <article
                key={req.id}
                data-testid={`perm-request-card-${req.id}`}
                className="flex flex-col gap-3 p-4 sm:flex-row sm:items-start sm:justify-between"
              >
                <div className="space-y-1.5 min-w-0">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-mono text-xs font-bold text-[#18181B]">REQ-{req.id}</span>
                    <span
                      className={`rounded-full border px-2 py-0.5 text-[10px] font-bold uppercase ${statusBadge(
                        req.status
                      )}`}
                    >
                      {req.status}
                    </span>
                    <span className="rounded bg-[#F4F4F5] px-2 py-0.5 text-[11px] font-bold text-[#18181B]">
                      {req.moduleDisplayName} · {req.requestedOperation}
                    </span>
                    {req.requestedDurationHours && (
                      <span className="inline-flex items-center gap-1 text-[11px] text-amber-800">
                        <Clock className="h-3 w-3" />
                        Requested {req.requestedDurationHours}h
                      </span>
                    )}
                  </div>
                  <p className="text-xs text-[#3F3F46]">
                    Requested by <strong>{req.moderatorName}</strong> ({req.moderatorEmail}) on{' '}
                    {formatDateTime(req.createdAt)}
                  </p>
                  <p className="rounded-lg bg-[#F8F9FA] px-3 py-2 text-xs text-[#18181B]">
                    <strong>Justification:</strong> {req.reason}
                  </p>
                  {req.decisionReason && (
                    <p className="text-xs text-[#52525B]">
                      <strong>Admin Decision:</strong> {req.decisionReason}
                      {req.approvedOperation ? ` (Granted: ${req.approvedOperation})` : ''}
                      {req.expiresAt ? ` · Expires ${formatDateTime(req.expiresAt)}` : ''}
                    </p>
                  )}
                </div>

                {req.status === 'PENDING' && (
                  <div className="flex shrink-0 items-center gap-2">
                    <button
                      type="button"
                      onClick={() => openModal(req, 'APPROVE')}
                      data-testid={`approve-perm-req-${req.id}`}
                      className="inline-flex min-h-[38px] items-center gap-1.5 rounded-lg bg-emerald-600 px-3.5 py-1.5 text-xs font-semibold text-white hover:bg-emerald-700"
                    >
                      <CheckCircle2 className="h-3.5 w-3.5" />
                      Approve
                    </button>
                    <button
                      type="button"
                      onClick={() => openModal(req, 'REJECT')}
                      data-testid={`reject-perm-req-${req.id}`}
                      className="inline-flex min-h-[38px] items-center gap-1.5 rounded-lg bg-[#D32F2F] px-3.5 py-1.5 text-xs font-semibold text-white hover:bg-[#B71C1C]"
                    >
                      <XCircle className="h-3.5 w-3.5" />
                      Reject
                    </button>
                  </div>
                )}
              </article>
            ))}
          </div>
        )}
      </section>

      {/* Approve / Reject Confirmation Modal */}
      {activeRequest && (
        <div
          role="dialog"
          aria-modal="true"
          aria-label="Review Moderator Permission Request"
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4"
        >
          <div className="max-h-[90vh] w-full max-w-md overflow-y-auto rounded-2xl border border-[#E4E4E7] bg-white p-6 shadow-xl space-y-4">
            <div className="flex items-start justify-between">
              <div>
                <h3 className="text-base font-bold text-[#18181B]">
                  {modalMode === 'APPROVE'
                    ? 'Approve Moderator Permission Request'
                    : 'Reject Moderator Permission Request'}
                </h3>
                <p className="text-xs text-[#52525B]">
                  REQ-{activeRequest.id} · {activeRequest.moderatorEmail} · {activeRequest.moduleDisplayName}
                </p>
              </div>
              <button
                type="button"
                aria-label="Close modal"
                onClick={() => setActiveRequest(null)}
                className="rounded-lg p-1 text-[#71717A] hover:bg-[#F4F4F5]"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            {modalMode === 'APPROVE' && (
              <>
                <label className="block text-xs font-semibold text-[#18181B]">
                  Operation to Grant (exact requested or lower/alternate operation)
                  <select
                    value={grantedOperation}
                    onChange={(e) => setGrantedOperation(e.target.value as PermissionOperation)}
                    data-testid="approve-req-operation-select"
                    className="mt-1 w-full rounded-lg border border-[#E4E4E7] bg-white px-3 py-2 text-sm"
                  >
                    {OPERATIONS.map((op) => (
                      <option key={op} value={op}>
                        {op}
                        {op === activeRequest.requestedOperation ? ' (Requested)' : ''}
                      </option>
                    ))}
                  </select>
                </label>

                <div className="space-y-2">
                  <p className="text-xs font-semibold text-[#18181B]">Grant Duration</p>
                  <div className="flex items-center gap-3 text-xs">
                    <label className="inline-flex items-center gap-1.5 font-medium">
                      <input
                        type="radio"
                        name="reqDurationMode"
                        checked={durationMode === 'TEMPORARY'}
                        onChange={() => setDurationMode('TEMPORARY')}
                        className="accent-[#D32F2F]"
                      />
                      Temporary
                    </label>
                    <label className="inline-flex items-center gap-1.5 font-medium">
                      <input
                        type="radio"
                        name="reqDurationMode"
                        checked={durationMode === 'PERMANENT'}
                        onChange={() => setDurationMode('PERMANENT')}
                        className="accent-[#D32F2F]"
                      />
                      Permanent
                    </label>
                  </div>
                  {durationMode === 'TEMPORARY' && (
                    <label className="block text-xs font-semibold text-[#18181B]">
                      Duration (Hours, 1–720)
                      <input
                        type="number"
                        min={1}
                        max={720}
                        value={durationHours}
                        onChange={(e) => setDurationHours(e.target.value)}
                        data-testid="approve-req-duration-hours"
                        className="mt-1 w-full rounded-lg border border-[#E4E4E7] px-3 py-1.5 text-sm"
                      />
                    </label>
                  )}
                </div>
              </>
            )}

            <label className="block text-xs font-semibold text-[#18181B]">
              {modalMode === 'APPROVE'
                ? 'Decision Audit Note (optional)'
                : 'Rejection Reason (mandatory, min 5 characters)'}
              <textarea
                rows={3}
                value={decisionReason}
                onChange={(e) => setDecisionReason(e.target.value)}
                data-testid="review-req-decision-reason"
                placeholder={
                  modalMode === 'APPROVE'
                    ? 'Enter approval scope or reminder...'
                    : 'Explain why this permission request is denied...'
                }
                className="mt-1 w-full rounded-lg border border-[#E4E4E7] px-3 py-2 text-sm"
              />
            </label>

            {modalError && (
              <p role="alert" className="text-xs font-semibold text-[#D32F2F]">
                {modalError}
              </p>
            )}

            <div className="flex justify-end gap-2">
              <button
                type="button"
                disabled={submitting}
                onClick={() => setActiveRequest(null)}
                className="rounded-lg border border-[#E4E4E7] px-4 py-2 text-xs font-semibold text-[#3F3F46]"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={submitting}
                onClick={() => void handleSubmitDecision()}
                data-testid="confirm-perm-req-decision-btn"
                className={`inline-flex items-center gap-1.5 rounded-lg px-4 py-2 text-xs font-semibold text-white disabled:opacity-60 ${
                  modalMode === 'APPROVE'
                    ? 'bg-emerald-600 hover:bg-emerald-700'
                    : 'bg-[#D32F2F] hover:bg-[#B71C1C]'
                }`}
              >
                <ShieldCheck className="h-3.5 w-3.5" />
                {submitting
                  ? 'Saving...'
                  : modalMode === 'APPROVE'
                    ? 'Confirm Approval'
                    : 'Confirm Rejection'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
