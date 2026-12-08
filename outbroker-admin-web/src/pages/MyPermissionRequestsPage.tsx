import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  Clock,
  KeyRound,
  Lock,
  RefreshCw,
  Send,
  XCircle,
} from 'lucide-react';
import { useAdminAuth } from '../context/AdminAuthContext';
import { adminModeratorApi } from '../services/adminModeratorApi';
import type {
  EffectiveModulePermission,
  PermissionModuleItem,
  PermissionOperation,
  PermissionRequestItem,
} from '../types/admin';

interface MyPermissionRequestsPageProps {
  refreshSignal?: number;
}

const REQUESTABLE_OPERATIONS: PermissionOperation[] = [
  'WRITE',
  'CREATE',
  'EDIT',
  'MODIFY',
  'DELETE',
];

function formatDateTime(iso?: string | null): string {
  if (!iso) return '—';
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? iso : d.toLocaleString();
}

function statusPill(status: string): string {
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

export function MyPermissionRequestsPage({ refreshSignal = 0 }: MyPermissionRequestsPageProps) {
  const { accessToken, isModerator, refreshPermissions } = useAdminAuth();
  const [permissions, setPermissions] = useState<EffectiveModulePermission[]>([]);
  const [availableModules, setAvailableModules] = useState<PermissionModuleItem[]>([]);
  const [requests, setRequests] = useState<PermissionRequestItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  // Request submission form
  const [moduleKey, setModuleKey] = useState('');
  const [operation, setOperation] = useState<PermissionOperation>('WRITE');
  const [reason, setReason] = useState('');
  const [durationHours, setDurationHours] = useState('24');
  const [submitting, setSubmitting] = useState(false);

  const loadData = useCallback(async () => {
    if (!accessToken) return;
    setLoading(true);
    setError(null);
    try {
      const [myPerms, myReqs] = await Promise.all([
        adminModeratorApi.getMyPermissions(accessToken),
        isModerator ? adminModeratorApi.listMyPermissionRequests(accessToken) : Promise.resolve([]),
      ]);
      setPermissions(myPerms.permissions ?? []);
      setAvailableModules(myPerms.availableModules ?? []);
      setRequests(myReqs);
      await refreshPermissions();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to load your permissions and requests.');
    } finally {
      setLoading(false);
    }
  }, [accessToken, isModerator, refreshPermissions]);

  useEffect(() => {
    void loadData();
  }, [loadData, refreshSignal]);

  const requestableModules = useMemo(() => {
    const assignedKeys = new Set(permissions.filter((p) => p.canRead).map((p) => p.moduleKey));
    return availableModules.filter(
      (m) => m.allowModeratorGrant && assignedKeys.has(m.moduleKey)
    );
  }, [availableModules, permissions]);

  useEffect(() => {
    if (!moduleKey && requestableModules.length > 0) {
      setModuleKey(requestableModules[0].moduleKey);
    }
  }, [moduleKey, requestableModules]);

  const handleSubmitRequest = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!accessToken) return;
    setError(null);
    setNotice(null);
    if (!moduleKey) {
      setError('Select an authorized module first.');
      return;
    }
    if (reason.trim().length < 5) {
      setError('Please provide a justification (at least 5 characters) for the Administrator.');
      return;
    }
    const parsedHours = durationHours.trim() ? Number(durationHours) : null;
    if (parsedHours !== null && (!Number.isFinite(parsedHours) || parsedHours < 1 || parsedHours > 720)) {
      setError('Requested duration must be between 1 and 720 hours, or left blank.');
      return;
    }

    setSubmitting(true);
    try {
      const created = await adminModeratorApi.submitPermissionRequest(accessToken, {
        moduleKey,
        requestedOperation: operation,
        reason: reason.trim(),
        requestedDurationHours: parsedHours !== null ? Math.round(parsedHours) : null,
      });
      setReason('');
      setNotice(
        `Submitted request REQ-${created.id} for ${created.requestedOperation} on ${created.moduleDisplayName}. Status is PENDING until approved by the Administrator.`
      );
      await loadData();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to submit permission request.');
    } finally {
      setSubmitting(false);
    }
  };

  const handleCancel = async (requestId: number) => {
    if (!accessToken) return;
    setError(null);
    setNotice(null);
    try {
      await adminModeratorApi.cancelMyPermissionRequest(accessToken, requestId);
      setNotice(`Cancelled pending request REQ-${requestId}.`);
      await loadData();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to cancel request.');
    }
  };

  return (
    <div className="space-y-5" data-testid="my-permission-requests-page">
      <section className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <span className="inline-flex items-center gap-1.5 rounded-full bg-zinc-900 px-2.5 py-0.5 text-xs font-bold uppercase tracking-wide text-white">
              <KeyRound className="h-3.5 w-3.5" aria-hidden="true" />
              Moderator Self-Service Portal
            </span>
            <h2 className="mt-1 text-xl font-bold text-[#18181B]">
              My Active Permissions &amp; Access Requests
            </h2>
            <p className="text-xs text-[#52525B]">
              View your current server-enforced module permissions and request elevated access from the Administrator when needed.
            </p>
          </div>
          <button
            type="button"
            onClick={() => void loadData()}
            disabled={loading}
            className="inline-flex min-h-[40px] items-center gap-1.5 rounded-lg border border-[#E4E4E7] bg-white px-3.5 py-2 text-xs font-semibold text-[#18181B] hover:border-[#D32F2F]"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
            Sync Live Permissions
          </button>
        </div>

        <div className="mt-4 flex items-start gap-2.5 rounded-xl border border-amber-200 bg-amber-50/80 px-4 py-3 text-xs text-amber-900">
          <Lock className="mt-0.5 h-4 w-4 shrink-0 text-amber-700" aria-hidden="true" />
          <p>
            <strong>Zero Self-Escalation Policy:</strong> Submitting a request grants <strong>zero</strong> immediate access. Property approval/rejection, verification approval/rejection, document verification, User Management, Moderator Management, and System Settings are permanently restricted to the single designated <strong>ADMIN</strong>.
          </p>
        </div>

        {notice && (
          <div
            role="status"
            data-testid="my-perm-notice"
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

      {/* Active Effective Permissions */}
      <section className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs space-y-3">
        <h3 className="text-sm font-bold uppercase tracking-wider text-[#18181B]">
          Current Authorized Modules ({permissions.length})
        </h3>
        {permissions.length === 0 ? (
          <div
            className="rounded-xl border border-dashed border-[#D4D4D8] bg-[#FAFAFA] p-6 text-center text-xs text-[#52525B]"
            data-testid="no-assigned-modules-notice"
          >
            No modules are currently assigned to your moderator account. Contact the Administrator to request initial READ-ONLY module assignment.
          </div>
        ) : (
          <div className="grid grid-cols-1 gap-3 md:grid-cols-2" data-testid="my-effective-permissions">
            {permissions.map((perm) => (
              <div
                key={perm.moduleKey}
                className="rounded-xl border border-[#E4E4E7] bg-[#F8F9FA] p-4 space-y-2"
              >
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <p className="text-sm font-bold text-[#18181B]">{perm.displayName}</p>
                    <p className="font-mono text-[10px] text-[#71717A]">{perm.moduleKey}</p>
                  </div>
                  {perm.expiresAt ? (
                    <span className="inline-flex items-center gap-1 rounded-full bg-amber-100 px-2 py-0.5 text-[10px] font-bold text-amber-800">
                      <Clock className="h-3 w-3" />
                      Expires {formatDateTime(perm.expiresAt)}
                    </span>
                  ) : (
                    <span className="rounded-full bg-emerald-50 px-2 py-0.5 text-[10px] font-bold text-emerald-700">
                      Active
                    </span>
                  )}
                </div>
                <div className="flex flex-wrap gap-1.5 text-[10px] font-bold">
                  {(
                    [
                      ['READ', perm.canRead],
                      ['WRITE', perm.canWrite],
                      ['CREATE', perm.canCreate],
                      ['EDIT', perm.canEdit],
                      ['MODIFY', perm.canModify],
                      ['DELETE', perm.canDelete],
                    ] as const
                  ).map(([label, enabled]) => (
                    <span
                      key={label}
                      className={`rounded px-2 py-0.5 ${
                        enabled
                          ? 'bg-emerald-600 text-white'
                          : 'border border-zinc-200 bg-white text-zinc-400'
                      }`}
                    >
                      {label}: {enabled ? 'ON' : 'OFF'}
                    </span>
                  ))}
                </div>
              </div>
            ))}
          </div>
        )}
      </section>

      {/* Request Elevated Permission Form */}
      {isModerator && (
        <section className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs space-y-4">
          <div>
            <h3 className="text-sm font-bold uppercase tracking-wider text-[#18181B]">
              Request Elevated Permission from Administrator
            </h3>
            <p className="text-xs text-[#52525B]">
              You may request elevated operations only for modules you are already assigned to view.
            </p>
          </div>
          {requestableModules.length === 0 ? (
            <p className="text-xs text-[#71717A]">
              You must have at least one assigned READ-ONLY module before submitting an elevated permission request.
            </p>
          ) : (
            <form onSubmit={(e) => void handleSubmitRequest(e)} className="space-y-3">
              <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
                <label className="text-xs font-semibold text-[#18181B]">
                  Authorized Module
                  <select
                    value={moduleKey}
                    onChange={(e) => setModuleKey(e.target.value)}
                    data-testid="request-module-select"
                    className="mt-1 w-full rounded-lg border border-[#E4E4E7] bg-white px-3 py-2 text-sm"
                  >
                    {requestableModules.map((m) => (
                      <option key={m.moduleKey} value={m.moduleKey}>
                        {m.displayName}
                      </option>
                    ))}
                  </select>
                </label>

                <label className="text-xs font-semibold text-[#18181B]">
                  Requested Operation
                  <select
                    value={operation}
                    onChange={(e) => setOperation(e.target.value as PermissionOperation)}
                    data-testid="request-operation-select"
                    className="mt-1 w-full rounded-lg border border-[#E4E4E7] bg-white px-3 py-2 text-sm"
                  >
                    {REQUESTABLE_OPERATIONS.map((op) => (
                      <option key={op} value={op}>
                        {op}
                      </option>
                    ))}
                  </select>
                </label>

                <label className="text-xs font-semibold text-[#18181B]">
                  Requested Duration (Hours, optional)
                  <input
                    type="number"
                    min={1}
                    max={720}
                    value={durationHours}
                    onChange={(e) => setDurationHours(e.target.value)}
                    data-testid="request-duration-input"
                    placeholder="e.g. 24"
                    className="mt-1 w-full rounded-lg border border-[#E4E4E7] px-3 py-2 text-sm"
                  />
                </label>
              </div>

              <label className="block text-xs font-semibold text-[#18181B]">
                Justification for Administrator (min 5 characters)
                <textarea
                  rows={2}
                  required
                  value={reason}
                  onChange={(e) => setReason(e.target.value)}
                  data-testid="request-reason-input"
                  placeholder="Explain why you need this permission and for which operational task..."
                  className="mt-1 w-full rounded-lg border border-[#E4E4E7] px-3 py-2 text-sm"
                />
              </label>

              <button
                type="submit"
                disabled={submitting}
                data-testid="submit-permission-request-btn"
                className="inline-flex min-h-[42px] items-center gap-2 rounded-lg bg-[#D32F2F] px-4 py-2 text-xs font-semibold text-white hover:bg-[#B71C1C] disabled:opacity-60"
              >
                <Send className="h-3.5 w-3.5" />
                {submitting ? 'Submitting...' : 'Submit Request for ADMIN Review'}
              </button>
            </form>
          )}
        </section>
      )}

      {/* Request History */}
      <section className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs space-y-3">
        <h3 className="text-sm font-bold uppercase tracking-wider text-[#18181B]">
          My Request History ({requests.length})
        </h3>
        {requests.length === 0 ? (
          <p className="text-xs text-[#71717A]" data-testid="my-requests-empty">
            You have not submitted any permission requests yet.
          </p>
        ) : (
          <ul className="space-y-2" data-testid="my-requests-list">
            {requests.map((req) => (
              <li
                key={req.id}
                data-testid={`my-request-row-${req.id}`}
                className="flex flex-col gap-2 rounded-xl border border-[#E4E4E7] bg-[#FAFAFA] p-3.5 sm:flex-row sm:items-start sm:justify-between"
              >
                <div className="space-y-1 text-xs">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-mono font-bold text-[#18181B]">REQ-{req.id}</span>
                    <span
                      className={`rounded-full border px-2 py-0.5 text-[10px] font-bold uppercase ${statusPill(
                        req.status
                      )}`}
                    >
                      {req.status}
                    </span>
                    <span className="font-semibold text-[#18181B]">
                      {req.moduleDisplayName} · {req.requestedOperation}
                    </span>
                  </div>
                  <p className="text-[#3F3F46]">{req.reason}</p>
                  {req.decisionReason && (
                    <p className="text-[#52525B]">
                      <strong>Administrator Decision:</strong> {req.decisionReason}
                      {req.expiresAt ? ` · Expires ${formatDateTime(req.expiresAt)}` : ''}
                    </p>
                  )}
                </div>
                {req.status === 'PENDING' && (
                  <button
                    type="button"
                    onClick={() => void handleCancel(req.id)}
                    data-testid={`cancel-my-request-${req.id}`}
                    className="inline-flex shrink-0 items-center gap-1 rounded-lg border border-[#E4E4E7] bg-white px-3 py-1.5 text-xs font-semibold text-[#52525B] hover:border-[#D32F2F] hover:text-[#D32F2F]"
                  >
                    <XCircle className="h-3.5 w-3.5" />
                    Cancel
                  </button>
                )}
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  );
}
