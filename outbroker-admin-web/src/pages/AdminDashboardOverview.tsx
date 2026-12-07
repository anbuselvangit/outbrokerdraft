import { useCallback, useEffect, useState } from 'react';
import {
  AlertCircle,
  ArrowRight,
  Building2,
  CheckCircle2,
  Clock,
  Eye,
  FileWarning,
  KeyRound,
  MessageSquareWarning,
  RefreshCw,
  SearchCheck,
  Server,
  ShieldCheck,
  UserCheck,
  XCircle,
} from 'lucide-react';
import { DocumentStatusBadge, PropertyStatusBadge } from '../components/StatusBadges';
import { useAdminAuth } from '../context/AdminAuthContext';
import { useIsMobileViewport } from '../hooks/useIsMobileViewport';
import { adminApprovalApi } from '../services/adminApprovalApi';
import { getApiBaseUrl } from '../services/apiClient';
import type {
  AdminDashboardSummary,
  AdminSectionId,
  ApprovalStatusFilter,
} from '../types/admin';
import {
  formatAdminDate,
  formatAdminTime,
  formatWaitingDuration,
} from '../utils/dateFormat';

interface AdminDashboardOverviewProps {
  onNavigate: (section: AdminSectionId) => void;
  onOpenQueueWithFilter: (status: ApprovalStatusFilter, documentStatus?: string) => void;
  onReviewProperty: (propertyId: number) => void;
  refreshSignal: number;
}

export function AdminDashboardOverview({
  onNavigate,
  onOpenQueueWithFilter,
  onReviewProperty,
  refreshSignal,
}: AdminDashboardOverviewProps) {
  const { admin, accessToken, backendHealth, refreshProfile, recheckBackend } = useAdminAuth();
  const isMobile = useIsMobileViewport();
  const [summary, setSummary] = useState<AdminDashboardSummary | null>(null);
  const [isLoadingSummary, setIsLoadingSummary] = useState(true);
  const [summaryError, setSummaryError] = useState<string | null>(null);
  const [statusNotice, setStatusNotice] = useState<string | null>(null);
  const [statusError, setStatusError] = useState<string | null>(null);
  const [isRefreshing, setIsRefreshing] = useState(false);

  const loadSummary = useCallback(async () => {
    if (!accessToken) return;
    setIsLoadingSummary(true);
    setSummaryError(null);
    try {
      const data = await adminApprovalApi.getDashboardSummary(accessToken);
      setSummary(data);
    } catch (err) {
      setSummaryError(
        err instanceof Error ? err.message : 'Unable to load dashboard statistics from backend.'
      );
    } finally {
      setIsLoadingSummary(false);
    }
  }, [accessToken]);

  useEffect(() => {
    void loadSummary();
  }, [loadSummary, refreshSignal]);

  const handleVerifySession = async () => {
    setIsRefreshing(true);
    setStatusNotice(null);
    setStatusError(null);
    try {
      const [profile] = await Promise.all([refreshProfile(), recheckBackend(), loadSummary()]);
      setStatusNotice(
        `Session verified with Spring Boot for ${profile.email} (ROLE_${profile.role}).`
      );
    } catch (err) {
      setStatusError(err instanceof Error ? err.message : 'Unable to verify active session.');
    } finally {
      setIsRefreshing(false);
    }
  };

  const kpiCards: Array<{
    id: string;
    label: string;
    value: number | null;
    icon: typeof Building2;
    accent: string;
    onClick: () => void;
  }> = [
    {
      id: 'kpi-total-properties',
      label: 'Total Properties',
      value: summary?.totalProperties ?? null,
      icon: Building2,
      accent: 'text-[#18181B] bg-[#F4F4F5]',
      onClick: () => onOpenQueueWithFilter('ALL'),
    },
    {
      id: 'kpi-pending-approval',
      label: 'Pending Approval',
      value: summary?.pendingApproval ?? null,
      icon: Clock,
      accent: 'text-amber-700 bg-amber-50',
      onClick: () => onOpenQueueWithFilter('PENDING_APPROVAL'),
    },
    {
      id: 'kpi-under-review',
      label: 'Under Review',
      value: summary?.underReview ?? null,
      icon: SearchCheck,
      accent: 'text-blue-700 bg-blue-50',
      onClick: () => onOpenQueueWithFilter('UNDER_REVIEW'),
    },
    {
      id: 'kpi-approved-properties',
      label: 'Approved Properties',
      value: summary?.approvedProperties ?? null,
      icon: CheckCircle2,
      accent: 'text-emerald-700 bg-emerald-50',
      onClick: () => onOpenQueueWithFilter('APPROVED'),
    },
    {
      id: 'kpi-rejected-properties',
      label: 'Rejected Properties',
      value: summary?.rejectedProperties ?? null,
      icon: XCircle,
      accent: 'text-[#D32F2F] bg-[#FFEBEE]',
      onClick: () => onOpenQueueWithFilter('REJECTED'),
    },
    {
      id: 'kpi-changes-requested',
      label: 'Changes Requested',
      value: summary?.changesRequested ?? null,
      icon: MessageSquareWarning,
      accent: 'text-orange-700 bg-orange-50',
      onClick: () => onOpenQueueWithFilter('CHANGES_REQUESTED'),
    },
    {
      id: 'kpi-docs-pending',
      label: 'Documents Pending Verification',
      value: summary?.documentsPendingVerification ?? null,
      icon: FileWarning,
      accent: 'text-[#D32F2F] bg-[#FFEBEE]',
      onClick: () => onOpenQueueWithFilter('ALL', 'PENDING_VERIFICATION'),
    },
  ];

  return (
    <div className="space-y-6">
      {admin?.mustChangePassword && (
        <section
          role="alert"
          data-testid="must-change-password-banner"
          className="flex flex-col gap-3 rounded-2xl border border-amber-300 bg-amber-50 p-4 shadow-xs sm:flex-row sm:items-center sm:justify-between"
        >
          <div className="flex items-start gap-3">
            <KeyRound className="mt-0.5 h-5 w-5 shrink-0 text-amber-800" aria-hidden="true" />
            <div>
              <h2 className="text-sm font-bold text-amber-950">
                Initial Administrator Password Rotation Required
              </h2>
              <p className="mt-0.5 text-xs text-amber-900">
                Your single-administrator account was provisioned with a bootstrap or recovery password. Rotate your password now in Security &amp; Settings to clear this security alert.
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={() => onNavigate('settings')}
            data-testid="rotate-initial-password-cta"
            className="inline-flex shrink-0 items-center justify-center gap-1.5 rounded-lg bg-[#D32F2F] px-3.5 py-2 text-xs font-semibold text-white transition hover:bg-[#B71C1C]"
          >
            Rotate Initial Password
            <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
          </button>
        </section>
      )}

      {/* Hero Status Banner */}
      <section className="rounded-2xl border border-[#E4E4E7] bg-white p-6 shadow-xs">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <span className="inline-flex items-center gap-1.5 rounded-full bg-[#FFEBEE] px-3 py-1 text-xs font-bold uppercase tracking-wide text-[#D32F2F]">
              <ShieldCheck className="h-3.5 w-3.5" aria-hidden="true" />
              Admin Session Active • Backend Enforced
            </span>
            <h2 className="mt-2 text-2xl font-bold text-[#18181B]">
              Welcome, {admin?.fullName}
            </h2>
            <p className="mt-1 text-sm text-[#52525B]">
              Live property approval counts and verification queue synced directly from PostgreSQL through Spring Security <code className="font-mono text-xs font-semibold text-[#18181B]">ADMIN_WEB</code> JWTs.
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-2.5">
            <button
              type="button"
              onClick={() => onOpenQueueWithFilter('PENDING_APPROVAL')}
              data-testid="open-approval-queue-cta"
              className="inline-flex items-center justify-center gap-2 rounded-lg border border-[#D32F2F] bg-white px-4 py-2.5 text-sm font-semibold text-[#D32F2F] transition hover:bg-[#FFEBEE]"
            >
              Open Approval Queue
              <ArrowRight className="h-4 w-4" aria-hidden="true" />
            </button>
            <button
              type="button"
              onClick={handleVerifySession}
              disabled={isRefreshing}
              data-testid="verify-session-button"
              className="inline-flex shrink-0 items-center justify-center gap-2 rounded-lg bg-[#D32F2F] px-4 py-2.5 text-sm font-semibold text-white transition hover:bg-[#B71C1C] disabled:opacity-60"
            >
              <RefreshCw className={`h-4 w-4 ${isRefreshing ? 'animate-spin' : ''}`} />
              {isRefreshing ? 'Verifying...' : 'Verify Session & API'}
            </button>
          </div>
        </div>

        {statusNotice && (
          <div
            role="status"
            className="mt-4 flex items-center gap-2 rounded-lg border border-emerald-200 bg-emerald-50 px-3.5 py-2.5 text-sm text-emerald-800"
          >
            <CheckCircle2 className="h-4 w-4 shrink-0" />
            <span>{statusNotice}</span>
          </div>
        )}
        {statusError && (
          <div
            role="alert"
            className="mt-4 rounded-lg border border-red-200 bg-[#FFEBEE] px-3.5 py-2.5 text-sm text-[#B71C1C]"
          >
            {statusError}
          </div>
        )}
      </section>

      {/* 7 Live Clickable Summary KPI Cards */}
      <section aria-label="Property approval summary statistics">
        <div className="mb-3 flex items-center justify-between">
          <h3 className="text-sm font-bold uppercase tracking-wider text-[#52525B]">
            Live Property &amp; Verification Metrics
          </h3>
          {summaryError && (
            <button
              type="button"
              onClick={() => void loadSummary()}
              className="text-xs font-semibold text-[#D32F2F] hover:underline"
            >
              Retry Load
            </button>
          )}
        </div>

        {summaryError && (
          <div
            role="alert"
            className="mb-4 flex items-center gap-2.5 rounded-xl border border-red-200 bg-[#FFEBEE] px-4 py-3 text-sm text-[#B71C1C]"
          >
            <AlertCircle className="h-4 w-4 shrink-0 text-[#D32F2F]" aria-hidden="true" />
            <span>{summaryError}</span>
          </div>
        )}

        <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
          {kpiCards.map((card) => {
            const Icon = card.icon;
            return (
              <button
                key={card.id}
                type="button"
                data-testid={card.id}
                onClick={card.onClick}
                className="group flex flex-col justify-between rounded-xl border border-[#E4E4E7] bg-white p-4 text-left transition hover:border-[#D32F2F] hover:shadow-xs focus:outline-none focus-visible:ring-2 focus-visible:ring-[#D32F2F]"
              >
                <div className="flex items-start justify-between gap-3">
                  <span className="text-xs font-semibold text-[#52525B] group-hover:text-[#18181B]">
                    {card.label}
                  </span>
                  <span className={`flex h-8 w-8 shrink-0 items-center justify-center rounded-lg ${card.accent}`}>
                    <Icon className="h-4 w-4" aria-hidden="true" />
                  </span>
                </div>
                <div className="mt-3 flex items-baseline justify-between">
                  {isLoadingSummary ? (
                    <span className="h-8 w-14 animate-pulse rounded bg-[#F4F4F5]" />
                  ) : (
                    <span className="text-3xl font-extrabold tabular-nums text-[#18181B]">
                      {card.value ?? '—'}
                    </span>
                  )}
                  <span className="text-xs font-semibold text-[#D32F2F] opacity-80 group-hover:opacity-100">
                    View →
                  </span>
                </div>
              </button>
            );
          })}
        </div>
      </section>

      {/* Pending Approval Preview Table */}
      <section className="rounded-2xl border border-[#E4E4E7] bg-white shadow-xs">
        <div className="flex flex-col gap-3 border-b border-[#E4E4E7] p-5 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <h3 className="text-base font-bold text-[#18181B]">
              Properties Awaiting Approval (Oldest First)
            </h3>
            <p className="text-xs text-[#52525B]">
              Submissions awaiting mandatory server-side verification before appearing in Android search.
            </p>
          </div>
          <button
            type="button"
            onClick={() => onOpenQueueWithFilter('PENDING_APPROVAL')}
            data-testid="view-full-queue-link"
            className="inline-flex items-center gap-1.5 rounded-lg border border-[#E4E4E7] bg-[#F8F9FA] px-3 py-1.5 text-xs font-semibold text-[#18181B] transition hover:border-[#D32F2F] hover:text-[#D32F2F]"
          >
            View Full Approval Queue
            <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
          </button>
        </div>

        {isMobile ? (
          <div className="divide-y divide-[#E4E4E7]" data-testid="overview-pending-mobile-cards">
            {isLoadingSummary ? (
              <div className="space-y-3 p-4">
                {Array.from({ length: 2 }).map((_, idx) => (
                  <div key={idx} className="h-28 animate-pulse rounded-xl bg-[#F4F4F5]" />
                ))}
              </div>
            ) : summary && summary.recentPending.length > 0 ? (
              summary.recentPending.map((item) => (
                <article key={item.propertyId} className="space-y-3 p-4">
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <span className="font-mono text-xs font-bold text-[#52525B]">
                        PROP-{item.propertyId}
                      </span>
                      <h4 className="truncate text-sm font-bold text-[#18181B]">{item.title}</h4>
                      <p className="text-xs text-[#52525B]">
                        {item.locality}, {item.city} • {item.propertyType.replace(/_/g, ' ')}
                      </p>
                    </div>
                    <PropertyStatusBadge status={item.status} />
                  </div>
                  <div className="grid grid-cols-2 gap-2 rounded-xl bg-[#F8F9FA] p-2.5 text-xs">
                    <div>
                      <span className="text-[#71717A]">Submitter</span>
                      <p className="truncate font-semibold text-[#18181B]">{item.submittedByName}</p>
                    </div>
                    <div>
                      <span className="text-[#71717A]">Waiting</span>
                      <p className="font-semibold tabular-nums text-amber-800">
                        {formatWaitingDuration(item.submittedAt)}
                      </p>
                    </div>
                    <div>
                      <span className="text-[#71717A]">Submitted</span>
                      <p className="font-medium tabular-nums text-[#18181B]">
                        {formatAdminDate(item.submittedAt)} {formatAdminTime(item.submittedAt)}
                      </p>
                    </div>
                    <div>
                      <span className="text-[#71717A]">Documents</span>
                      <div className="mt-0.5">
                        <DocumentStatusBadge status={item.documentSummaryStatus} />
                      </div>
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => onReviewProperty(item.propertyId)}
                    data-testid={`overview-review-btn-${item.propertyId}`}
                    className="inline-flex min-h-[44px] w-full items-center justify-center gap-1.5 rounded-lg bg-[#D32F2F] px-3 py-2 text-xs font-semibold text-white transition hover:bg-[#B71C1C]"
                  >
                    <Eye className="h-4 w-4" aria-hidden="true" />
                    Review Property
                  </button>
                </article>
              ))
            ) : (
              <div className="px-4 py-8 text-center text-sm text-[#52525B]">
                No properties are currently awaiting approval. New Android submissions will appear here automatically.
              </div>
            )}
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[780px] border-collapse text-left text-sm" data-testid="overview-pending-table">
              <thead>
                <tr className="border-b border-[#E4E4E7] bg-[#F8F9FA] text-xs font-semibold uppercase tracking-wider text-[#52525B]">
                  <th className="px-4 py-3">Property ID</th>
                  <th className="px-4 py-3">Property Title</th>
                  <th className="px-4 py-3">Submitted By</th>
                  <th className="px-4 py-3">Location</th>
                  <th className="px-4 py-3">Submitted</th>
                  <th className="px-4 py-3">Waiting</th>
                  <th className="px-4 py-3">Documents</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[#E4E4E7]">
                {isLoadingSummary ? (
                  Array.from({ length: 3 }).map((_, idx) => (
                    <tr key={idx}>
                      <td colSpan={9} className="px-4 py-3.5">
                        <div className="h-5 w-full animate-pulse rounded bg-[#F4F4F5]" />
                      </td>
                    </tr>
                  ))
                ) : summary && summary.recentPending.length > 0 ? (
                  summary.recentPending.map((item) => (
                    <tr key={item.propertyId} className="hover:bg-[#F8F9FA]">
                      <td className="px-4 py-3 font-mono text-xs font-bold text-[#18181B]">
                        PROP-{item.propertyId}
                      </td>
                      <td className="px-4 py-3 font-semibold text-[#18181B]">
                        <div className="max-w-[220px] truncate">{item.title}</div>
                        <div className="text-xs font-normal text-[#52525B]">{item.propertyType}</div>
                      </td>
                      <td className="px-4 py-3">
                        <div className="font-medium text-[#18181B]">{item.submittedByName}</div>
                        <div className="text-xs text-[#52525B]">
                          UID-{item.submitterId} • {item.submitterRole}
                        </div>
                      </td>
                      <td className="px-4 py-3 text-xs text-[#3F3F46]">
                        {item.locality}, {item.city}
                      </td>
                      <td className="px-4 py-3 text-xs tabular-nums text-[#3F3F46]">
                        <div className="font-medium text-[#18181B]">{formatAdminDate(item.submittedAt)}</div>
                        <div className="text-[#52525B]">{formatAdminTime(item.submittedAt)}</div>
                      </td>
                      <td className="px-4 py-3 text-xs font-semibold tabular-nums text-amber-800">
                        {formatWaitingDuration(item.submittedAt)}
                      </td>
                      <td className="px-4 py-3">
                        <div className="flex flex-col gap-1">
                          <span className="text-xs font-medium text-[#18181B]">
                            {item.verifiedDocumentCount}/{item.documentCount} verified
                          </span>
                          <DocumentStatusBadge status={item.documentSummaryStatus} />
                        </div>
                      </td>
                      <td className="px-4 py-3">
                        <PropertyStatusBadge status={item.status} />
                      </td>
                      <td className="px-4 py-3 text-right">
                        <button
                          type="button"
                          onClick={() => onReviewProperty(item.propertyId)}
                          data-testid={`overview-review-btn-${item.propertyId}`}
                          className="inline-flex items-center gap-1.5 rounded-lg bg-[#D32F2F] px-3 py-1.5 text-xs font-semibold text-white transition hover:bg-[#B71C1C]"
                        >
                          <Eye className="h-3.5 w-3.5" aria-hidden="true" />
                          Review
                        </button>
                      </td>
                    </tr>
                  ))
                ) : (
                  <tr>
                    <td colSpan={9} className="px-4 py-8 text-center text-sm text-[#52525B]">
                      No properties are currently awaiting approval. New Android submissions will appear here automatically.
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        )}
      </section>

      {/* Verified Session & Security Posture Cards */}
      <section className="grid grid-cols-1 gap-4 md:grid-cols-3">
        <div className="rounded-xl border border-[#E4E4E7] bg-white p-5">
          <div className="flex items-center gap-2.5 text-[#D32F2F]">
            <UserCheck className="h-5 w-5" />
            <h3 className="text-sm font-bold uppercase tracking-wide">Authenticated Admin</h3>
          </div>
          <dl className="mt-3 space-y-1.5 text-sm">
            <div className="flex justify-between gap-2">
              <dt className="text-[#52525B]">Email</dt>
              <dd className="truncate font-medium text-[#18181B]">{admin?.email}</dd>
            </div>
            <div className="flex justify-between gap-2">
              <dt className="text-[#52525B]">Role</dt>
              <dd className="font-bold text-[#D32F2F]">{admin?.role}</dd>
            </div>
            <div className="flex justify-between gap-2">
              <dt className="text-[#52525B]">Status</dt>
              <dd className="font-medium text-emerald-700">{admin?.status}</dd>
            </div>
          </dl>
        </div>

        <div className="rounded-xl border border-[#E4E4E7] bg-white p-5">
          <div className="flex items-center gap-2.5 text-[#D32F2F]">
            <KeyRound className="h-5 w-5" />
            <h3 className="text-sm font-bold uppercase tracking-wide">Security Safeguards</h3>
          </div>
          <ul className="mt-3 space-y-1.5 text-xs text-[#52525B]">
            <li>• Single-admin lock + disabled public setup (C1).</li>
            <li>• Cloudflare Access RS256 gateway filter on /api/v1/admin/**.</li>
            <li>• Server-side property approval + optimistic locking (C2).</li>
          </ul>
        </div>

        <div className="rounded-xl border border-[#E4E4E7] bg-white p-5">
          <div className="flex items-center gap-2.5 text-[#D32F2F]">
            <Server className="h-5 w-5" />
            <h3 className="text-sm font-bold uppercase tracking-wide">Shared Backend API</h3>
          </div>
          <dl className="mt-3 space-y-1.5 text-sm">
            <div className="flex justify-between gap-2">
              <dt className="text-[#52525B]">Endpoint</dt>
              <dd className="truncate font-mono text-xs text-[#18181B]">{getApiBaseUrl()}</dd>
            </div>
            <div className="flex justify-between gap-2">
              <dt className="text-[#52525B]">Service</dt>
              <dd className="font-medium text-[#18181B]">
                {backendHealth?.service ?? 'outbroker-api'}
              </dd>
            </div>
            <div className="flex justify-between gap-2">
              <dt className="text-[#52525B]">Users / Health</dt>
              <dd className="font-semibold text-emerald-700">
                {summary ? `${summary.totalUsers} users • ` : ''}
                {backendHealth?.status ?? 'CONNECTED'}
              </dd>
            </div>
          </dl>
          <button
            type="button"
            onClick={() => onNavigate('activity_logs')}
            className="mt-3 text-xs font-semibold text-[#D32F2F] hover:underline"
          >
            View Audit Console →
          </button>
        </div>
      </section>
    </div>
  );
}
