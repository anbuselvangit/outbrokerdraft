import { useCallback, useEffect, useState } from 'react';
import {
  AlertCircle,
  ChevronLeft,
  ChevronRight,
  Lock,
  RefreshCw,
  ScrollText,
  Search,
} from 'lucide-react';
import { useAdminAuth } from '../context/AdminAuthContext';
import { useIsMobileViewport } from '../hooks/useIsMobileViewport';
import { adminGovernanceApi } from '../services/adminGovernanceApi';
import type { AdminActivityLogRow, PagedResponse } from '../types/admin';
import { formatAdminDateTime, formatExactUtc } from '../utils/dateFormat';

export function ActivityLogsPage({ refreshSignal }: { refreshSignal: number }) {
  const { accessToken } = useAdminAuth();
  const isMobile = useIsMobileViewport();
  const [search, setSearch] = useState('');
  const [targetType, setTargetType] = useState('ALL');
  const [actionType, setActionType] = useState('ALL');
  const [page, setPage] = useState(0);
  const [data, setData] = useState<PagedResponse<AdminActivityLogRow> | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const loadLogs = useCallback(async () => {
    if (!accessToken) return;
    setIsLoading(true);
    setError(null);
    try {
      const res = await adminGovernanceApi.listActivityLogs(accessToken, {
        search,
        targetType,
        actionType,
        page,
        size: 20,
      });
      setData(res);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to fetch immutable activity logs.');
    } finally {
      setIsLoading(false);
    }
  }, [accessToken, search, targetType, actionType, page]);

  useEffect(() => {
    void loadLogs();
  }, [loadLogs, refreshSignal]);

  const rows = data?.content ?? [];
  const totalPages = Math.max(1, data?.totalPages ?? 1);
  const totalElements = data?.totalElements ?? 0;

  return (
    <div className="space-y-5" data-testid="activity-logs-page">
      <section className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <span className="inline-flex items-center gap-1.5 rounded-full bg-[#FFEBEE] px-2.5 py-0.5 text-xs font-bold uppercase tracking-wide text-[#D32F2F]">
              <Lock className="h-3.5 w-3.5" aria-hidden="true" />
              Append-Only Immutable Audit Trail
            </span>
            <h2 className="mt-1 text-xl font-bold text-[#18181B]">Admin Activity Logs</h2>
            <p className="text-xs text-[#52525B]">
              {totalElements} tamper-protected audit record{totalElements === 1 ? '' : 's'} — database triggers forbid UPDATE/DELETE on audit rows.
            </p>
          </div>
          <button
            type="button"
            onClick={() => void loadLogs()}
            disabled={isLoading}
            className="inline-flex items-center gap-1.5 rounded-lg border border-[#E4E4E7] bg-white px-3.5 py-2 text-xs font-semibold text-[#18181B] hover:border-[#D32F2F]"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${isLoading ? 'animate-spin' : ''}`} />
            Refresh
          </button>
        </div>

        <div className="mt-4 grid grid-cols-1 gap-3 md:grid-cols-4">
          <div className="relative md:col-span-2">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[#71717A]" />
            <input
              type="search"
              value={search}
              onChange={(e) => {
                setSearch(e.target.value);
                setPage(0);
              }}
              data-testid="logs-search-input"
              placeholder="Search audit summary or admin email..."
              className="w-full rounded-lg border border-[#E4E4E7] bg-white py-2 pl-9 pr-3 text-sm text-[#18181B] placeholder:text-[#A1A1AA] focus:border-[#D32F2F] focus:outline-none"
            />
          </div>

          <select
            aria-label="Filter logs by target type"
            value={targetType}
            onChange={(e) => {
              setTargetType(e.target.value);
              setPage(0);
            }}
            data-testid="logs-target-filter"
            className="rounded-lg border border-[#E4E4E7] bg-white px-3 py-2 text-sm text-[#18181B] focus:border-[#D32F2F] focus:outline-none"
          >
            <option value="ALL">All Target Types</option>
            <option value="PROPERTY">Property</option>
            <option value="DOCUMENT">Document</option>
            <option value="USER">User</option>
            <option value="PROPERTY_REPORT">Property Report</option>
            <option value="SYSTEM_SETTING">System Setting</option>
            <option value="ADMIN_SESSION">Admin Session</option>
          </select>

          <select
            aria-label="Filter logs by action type"
            value={actionType}
            onChange={(e) => {
              setActionType(e.target.value);
              setPage(0);
            }}
            data-testid="logs-action-filter"
            className="rounded-lg border border-[#E4E4E7] bg-white px-3 py-2 text-sm text-[#18181B] focus:border-[#D32F2F] focus:outline-none"
          >
            <option value="ALL">All Actions</option>
            <option value="APPROVE_PROPERTY">Approve Property</option>
            <option value="REJECT_PROPERTY">Reject Property</option>
            <option value="REQUEST_CHANGES">Request Changes</option>
            <option value="SUSPEND_PROPERTY">Suspend Property</option>
            <option value="SOFT_DELETE_PROPERTY">Soft-Delete Property</option>
            <option value="VERIFY_DOCUMENT">Verify Document</option>
            <option value="USER_STATUS_CHANGE">User Status Change</option>
            <option value="RESOLVE_REPORT">Resolve Report</option>
            <option value="UPDATE_SETTING">Update Setting</option>
            <option value="ADMIN_PASSWORD_ROTATED">Password Rotated</option>
          </select>
        </div>
      </section>

      {error && (
        <div
          role="alert"
          className="flex items-center justify-between gap-3 rounded-xl border border-red-200 bg-[#FFEBEE] px-4 py-3 text-sm text-[#B71C1C]"
        >
          <div className="flex items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0 text-[#D32F2F]" />
            <span>{error}</span>
          </div>
          <button
            type="button"
            onClick={() => void loadLogs()}
            className="rounded-md bg-white px-2.5 py-1 text-xs font-semibold text-[#D32F2F]"
          >
            Retry
          </button>
        </div>
      )}

      <section className="overflow-hidden rounded-2xl border border-[#E4E4E7] bg-white shadow-xs">
        {isMobile ? (
          <div className="divide-y divide-[#E4E4E7]" data-testid="activity-logs-mobile-cards">
            {isLoading ? (
              <div className="space-y-3 p-4">
                {Array.from({ length: 3 }).map((_, i) => (
                  <div key={i} className="h-24 animate-pulse rounded-xl bg-[#F4F4F5]" />
                ))}
              </div>
            ) : rows.length > 0 ? (
              rows.map((log) => (
                <article key={log.id} className="space-y-2 p-4">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <span className="font-mono text-xs font-bold text-[#18181B]">AUD-{log.id}</span>
                    <span className="inline-flex items-center gap-1 rounded bg-[#F4F4F5] px-2 py-0.5 font-mono text-[10px] font-bold text-[#18181B]">
                      <ScrollText className="h-3 w-3 text-[#D32F2F]" />
                      {log.actionType}
                    </span>
                  </div>
                  <p className="text-xs text-[#3F3F46]">{log.summary}</p>
                  <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-[#F8F9FA] px-2.5 py-1.5 text-[11px] text-[#52525B]">
                    <span className="font-mono">
                      {log.targetType}
                      {log.targetId != null ? ` #${log.targetId}` : ''} • {log.adminEmail}
                    </span>
                    <span className="font-mono text-[10px] text-[#71717A]">
                      {formatExactUtc(log.createdAt)}
                    </span>
                  </div>
                </article>
              ))
            ) : (
              <div className="px-6 py-12 text-center text-sm text-[#52525B]">
                No audit log entries matched your current filter.
              </div>
            )}
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[920px] border-collapse text-left text-sm" data-testid="activity-logs-table">
              <thead>
                <tr className="border-b border-[#E4E4E7] bg-[#F8F9FA] text-[11px] font-bold uppercase tracking-wider text-[#52525B]">
                  <th className="px-4 py-3">Log ID</th>
                  <th className="px-4 py-3">Admin</th>
                  <th className="px-4 py-3">Action</th>
                  <th className="px-4 py-3">Target</th>
                  <th className="px-4 py-3">Audit Summary</th>
                  <th className="px-4 py-3">Timestamp (Local &amp; Exact UTC)</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[#E4E4E7]">
                {isLoading ? (
                  Array.from({ length: 5 }).map((_, i) => (
                    <tr key={i}>
                      <td colSpan={6} className="px-4 py-3.5">
                        <div className="h-5 w-full animate-pulse rounded bg-[#F4F4F5]" />
                      </td>
                    </tr>
                  ))
                ) : rows.length > 0 ? (
                  rows.map((log) => (
                    <tr key={log.id} className="hover:bg-[#F8F9FA]">
                      <td className="px-4 py-3 font-mono text-xs font-bold text-[#18181B]">
                        AUD-{log.id}
                      </td>
                      <td className="px-4 py-3 text-xs font-medium text-[#18181B]">
                        {log.adminEmail}
                      </td>
                      <td className="px-4 py-3">
                        <span className="inline-flex items-center gap-1 rounded bg-[#F4F4F5] px-2 py-0.5 font-mono text-[11px] font-bold text-[#18181B]">
                          <ScrollText className="h-3 w-3 text-[#D32F2F]" />
                          {log.actionType}
                        </span>
                      </td>
                      <td className="px-4 py-3 font-mono text-xs text-[#52525B]">
                        {log.targetType}
                        {log.targetId != null ? ` #${log.targetId}` : ''}
                      </td>
                      <td className="max-w-md px-4 py-3 text-xs text-[#3F3F46]">{log.summary}</td>
                      <td className="px-4 py-3 text-xs tabular-nums text-[#52525B]">
                        <div>{formatAdminDateTime(log.createdAt)}</div>
                        <div className="font-mono text-[10px] text-[#71717A]">
                          {formatExactUtc(log.createdAt)}
                        </div>
                      </td>
                    </tr>
                  ))
                ) : (
                  <tr>
                    <td colSpan={6} className="px-6 py-12 text-center text-sm text-[#52525B]">
                      No audit log entries matched your current filter.
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        )}

        <div className="flex items-center justify-between border-t border-[#E4E4E7] bg-[#F8F9FA] px-5 py-3 text-xs text-[#52525B]">
          <span>
            Page <strong className="text-[#18181B]">{page + 1}</strong> of{' '}
            <strong className="text-[#18181B]">{totalPages}</strong> ({totalElements} total)
          </span>
          <div className="flex items-center gap-2">
            <button
              type="button"
              disabled={page <= 0 || isLoading}
              onClick={() => setPage((p) => Math.max(0, p - 1))}
              className="inline-flex items-center gap-1 rounded-lg border border-[#E4E4E7] bg-white px-3 py-1.5 font-semibold text-[#18181B] disabled:opacity-50"
            >
              <ChevronLeft className="h-3.5 w-3.5" />
              Previous
            </button>
            <button
              type="button"
              disabled={page + 1 >= totalPages || isLoading}
              onClick={() => setPage((p) => p + 1)}
              className="inline-flex items-center gap-1 rounded-lg border border-[#E4E4E7] bg-white px-3 py-1.5 font-semibold text-[#18181B] disabled:opacity-50"
            >
              Next
              <ChevronRight className="h-3.5 w-3.5" />
            </button>
          </div>
        </div>
      </section>
    </div>
  );
}
