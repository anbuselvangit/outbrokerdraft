import { useCallback, useEffect, useState } from 'react';
import {
  AlertCircle,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Eye,
  Flag,
  RefreshCw,
  ShieldAlert,
  X,
} from 'lucide-react';
import { PropertyStatusBadge } from '../components/StatusBadges';
import { useAdminAuth } from '../context/AdminAuthContext';
import { useActiveOperationGuard } from '../context/AdminOperationGuardContext';
import { useIsMobileViewport } from '../hooks/useIsMobileViewport';
import { adminGovernanceApi } from '../services/adminGovernanceApi';
import type { PagedResponse, PropertyReportRow } from '../types/admin';
import { formatAdminDateTime, formatExactUtc } from '../utils/dateFormat';

interface ReportedPropertiesPageProps {
  onReviewProperty: (propertyId: number) => void;
  refreshSignal: number;
}

export function ReportedPropertiesPage({
  onReviewProperty,
  refreshSignal,
}: ReportedPropertiesPageProps) {
  const { accessToken, isAdmin, hasPermission } = useAdminAuth();
  const canModifyReports = isAdmin || hasPermission('REPORTED_PROPERTIES', 'MODIFY');
  const canInspectProperty = isAdmin || hasPermission('PROPERTY_LISTINGS', 'READ');
  const isMobile = useIsMobileViewport();
  const [statusFilter, setStatusFilter] = useState<'ALL' | 'OPEN' | 'RESOLVED' | 'DISMISSED'>('OPEN');
  const [page, setPage] = useState(0);
  const [data, setData] = useState<PagedResponse<PropertyReportRow> | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [activeReport, setActiveReport] = useState<PropertyReportRow | null>(null);
  const [resolutionAction, setResolutionAction] = useState<'RESOLVED' | 'DISMISSED'>('RESOLVED');
  const [resolutionNote, setResolutionNote] = useState('');
  const [suspendListing, setSuspendListing] = useState(false);
  const [modalError, setModalError] = useState<string | null>(null);
  const [isSaving, setIsSaving] = useState(false);

  useActiveOperationGuard(activeReport !== null || isSaving, 'Property report resolution');

  const loadReports = useCallback(async () => {
    if (!accessToken) return;
    setIsLoading(true);
    setError(null);
    try {
      const res = await adminGovernanceApi.listReports(accessToken, {
        status: statusFilter,
        page,
        size: 15,
      });
      setData(res);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to fetch property abuse reports.');
    } finally {
      setIsLoading(false);
    }
  }, [accessToken, statusFilter, page]);

  useEffect(() => {
    void loadReports();
  }, [loadReports, refreshSignal]);

  const openResolveModal = (report: PropertyReportRow, action: 'RESOLVED' | 'DISMISSED') => {
    setActiveReport(report);
    setResolutionAction(action);
    setResolutionNote('');
    setSuspendListing(false);
    setModalError(null);
  };

  const handleResolveSubmit = async () => {
    if (!accessToken || !activeReport) return;
    const trimmed = resolutionNote.trim();
    if (trimmed.length < 5) {
      setModalError('Provide a resolution note of at least 5 characters for the audit log.');
      return;
    }
    setIsSaving(true);
    setModalError(null);
    setNotice(null);
    try {
      await adminGovernanceApi.resolveReport(accessToken, activeReport.id, {
        status: resolutionAction,
        resolutionNote: trimmed,
        suspendListing: resolutionAction === 'RESOLVED' ? suspendListing : false,
      });
      setNotice(
        `Report #${activeReport.id} marked ${resolutionAction}${
          resolutionAction === 'RESOLVED' && suspendListing
            ? ' and property listing suspended from customer marketplace.'
            : '.'
        }`
      );
      setActiveReport(null);
      await loadReports();
    } catch (err) {
      setModalError(err instanceof Error ? err.message : 'Unable to save report decision.');
    } finally {
      setIsSaving(false);
    }
  };

  const rows = data?.content ?? [];
  const totalPages = Math.max(1, data?.totalPages ?? 1);
  const totalElements = data?.totalElements ?? 0;

  return (
    <div className="space-y-5" data-testid="reported-properties-page">
      <section className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <span className="inline-flex items-center gap-1.5 rounded-full bg-[#FFEBEE] px-2.5 py-0.5 text-xs font-bold uppercase tracking-wide text-[#D32F2F]">
              <Flag className="h-3.5 w-3.5" aria-hidden="true" />
              Trust &amp; Safety Moderation
            </span>
            <h2 className="mt-1 text-xl font-bold text-[#18181B]">Reported Properties</h2>
            <p className="text-xs text-[#52525B]">
              {totalElements} report{totalElements === 1 ? '' : 's'} submitted by Android customers for broker impersonation, fraud, or inaccurate details.
            </p>
          </div>
          <div className="flex items-center gap-2">
            <select
              aria-label="Filter reports by status"
              value={statusFilter}
              onChange={(e) => {
                setStatusFilter(e.target.value as 'ALL' | 'OPEN' | 'RESOLVED' | 'DISMISSED');
                setPage(0);
              }}
              data-testid="reports-status-filter"
              className="rounded-lg border border-[#E4E4E7] bg-white px-3 py-2 text-xs font-semibold text-[#18181B] focus:border-[#D32F2F] focus:outline-none"
            >
              <option value="OPEN">Open Reports</option>
              <option value="ALL">All Reports</option>
              <option value="RESOLVED">Resolved</option>
              <option value="DISMISSED">Dismissed</option>
            </select>
            <button
              type="button"
              onClick={() => void loadReports()}
              disabled={isLoading}
              className="inline-flex items-center gap-1.5 rounded-lg border border-[#E4E4E7] bg-white px-3 py-2 text-xs font-semibold text-[#18181B] hover:border-[#D32F2F]"
            >
              <RefreshCw className={`h-3.5 w-3.5 ${isLoading ? 'animate-spin' : ''}`} />
              Refresh
            </button>
          </div>
        </div>

        {notice && (
          <div
            role="status"
            data-testid="reports-notice"
            className="mt-4 flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-2.5 text-xs font-medium text-emerald-800"
          >
            <CheckCircle2 className="h-4 w-4 shrink-0" />
            <span>{notice}</span>
          </div>
        )}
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
            onClick={() => void loadReports()}
            className="rounded-md bg-white px-2.5 py-1 text-xs font-semibold text-[#D32F2F]"
          >
            Retry
          </button>
        </div>
      )}

      <section className="overflow-hidden rounded-2xl border border-[#E4E4E7] bg-white shadow-xs">
        {isMobile ? (
          <div className="divide-y divide-[#E4E4E7]" data-testid="reports-mobile-cards">
            {isLoading ? (
              <div className="space-y-3 p-4">
                {Array.from({ length: 2 }).map((_, i) => (
                  <div key={i} className="h-32 animate-pulse rounded-xl bg-[#F4F4F5]" />
                ))}
              </div>
            ) : rows.length > 0 ? (
              rows.map((r) => (
                <article key={r.id} className="space-y-3 p-4">
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <div className="flex flex-wrap items-center gap-1.5">
                        <span className="font-mono text-xs font-bold text-[#18181B]">RPT-{r.id}</span>
                        <span className="rounded bg-[#FFEBEE] px-2 py-0.5 text-[10px] font-bold text-[#B71C1C]">
                          {r.reasonCategory}
                        </span>
                      </div>
                      <button
                        type="button"
                        onClick={() => onReviewProperty(r.propertyId)}
                        className="mt-1 text-left text-sm font-bold text-[#D32F2F] hover:underline"
                      >
                        PROP-{r.propertyId}: {r.propertyTitle}
                      </button>
                    </div>
                    <span
                      className={`shrink-0 inline-flex rounded-full px-2.5 py-0.5 text-xs font-bold ${
                        r.status === 'OPEN'
                          ? 'bg-amber-50 text-amber-800'
                          : r.status === 'RESOLVED'
                            ? 'bg-emerald-50 text-emerald-700'
                            : 'bg-zinc-100 text-zinc-700'
                      }`}
                    >
                      {r.status}
                    </span>
                  </div>

                  <p className="text-xs text-[#3F3F46]">{r.details}</p>
                  {r.resolutionNote && (
                    <p className="rounded-lg bg-emerald-50 px-2.5 py-1.5 text-xs text-emerald-800">
                      <strong>Resolution:</strong> {r.resolutionNote}
                    </p>
                  )}

                  <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl bg-[#F8F9FA] px-3 py-2 text-[11px] text-[#52525B]">
                    <span>
                      Reporter: <strong className="text-[#18181B]">{r.reporterName}</strong>
                    </span>
                    <span className="font-mono text-[10px]">{formatExactUtc(r.createdAt)}</span>
                  </div>

                  <div className="flex flex-wrap gap-2">
                    {canInspectProperty && (
                      <button
                        type="button"
                        onClick={() => onReviewProperty(r.propertyId)}
                        className="inline-flex min-h-[44px] flex-1 items-center justify-center gap-1 rounded-lg border border-[#E4E4E7] bg-white px-3 py-2 text-xs font-semibold text-[#18181B]"
                      >
                        <Eye className="h-3.5 w-3.5" />
                        Inspect
                      </button>
                    )}
                    {r.status === 'OPEN' && canModifyReports && (
                      <>
                        <button
                          type="button"
                          onClick={() => openResolveModal(r, 'RESOLVED')}
                          data-testid={`resolve-report-btn-${r.id}`}
                          className="inline-flex min-h-[44px] flex-1 items-center justify-center gap-1 rounded-lg bg-[#D32F2F] px-3 py-2 text-xs font-semibold text-white hover:bg-[#B71C1C]"
                        >
                          <ShieldAlert className="h-3.5 w-3.5" />
                          Resolve
                        </button>
                        <button
                          type="button"
                          onClick={() => openResolveModal(r, 'DISMISSED')}
                          data-testid={`dismiss-report-btn-${r.id}`}
                          className="inline-flex min-h-[44px] items-center justify-center rounded-lg border border-[#E4E4E7] bg-white px-3 py-2 text-xs font-semibold text-[#52525B]"
                        >
                          Dismiss
                        </button>
                      </>
                    )}
                  </div>
                </article>
              ))
            ) : (
              <div className="px-6 py-12 text-center text-sm text-[#52525B]">
                No property reports found for the selected status filter.
              </div>
            )}
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[960px] border-collapse text-left text-sm" data-testid="reports-table">
              <thead>
                <tr className="border-b border-[#E4E4E7] bg-[#F8F9FA] text-[11px] font-bold uppercase tracking-wider text-[#52525B]">
                  <th className="px-4 py-3">Report</th>
                  <th className="px-4 py-3">Property</th>
                  <th className="px-4 py-3">Reporter</th>
                  <th className="px-4 py-3">Category &amp; Details</th>
                  <th className="px-4 py-3">Submitted (UTC)</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[#E4E4E7]">
                {isLoading ? (
                  Array.from({ length: 3 }).map((_, i) => (
                    <tr key={i}>
                      <td colSpan={7} className="px-4 py-4">
                        <div className="h-5 w-full animate-pulse rounded bg-[#F4F4F5]" />
                      </td>
                    </tr>
                  ))
                ) : rows.length > 0 ? (
                  rows.map((r) => (
                    <tr key={r.id} className="hover:bg-[#F8F9FA]">
                      <td className="px-4 py-3 font-mono text-xs font-bold text-[#18181B]">
                        RPT-{r.id}
                      </td>
                      <td className="px-4 py-3">
                        <button
                          type="button"
                          onClick={() => onReviewProperty(r.propertyId)}
                          className="text-left font-semibold text-[#D32F2F] hover:underline"
                        >
                          PROP-{r.propertyId}: {r.propertyTitle}
                        </button>
                        <div className="mt-1">
                          <PropertyStatusBadge status={r.propertyStatus} />
                        </div>
                      </td>
                      <td className="px-4 py-3">
                        <div className="font-medium text-[#18181B]">{r.reporterName}</div>
                        <div className="text-xs text-[#52525B]">{r.reporterEmail}</div>
                      </td>
                      <td className="max-w-xs px-4 py-3">
                        <span className="inline-block rounded bg-[#FFEBEE] px-2 py-0.5 text-[11px] font-bold text-[#B71C1C]">
                          {r.reasonCategory}
                        </span>
                        <p className="mt-1 text-xs text-[#3F3F46]">{r.details}</p>
                        {r.resolutionNote && (
                          <p className="mt-1 text-[11px] text-emerald-700">
                            <strong>Resolution:</strong> {r.resolutionNote}
                          </p>
                        )}
                      </td>
                      <td className="px-4 py-3 text-xs tabular-nums text-[#52525B]">
                        <div>{formatAdminDateTime(r.createdAt)}</div>
                        <div className="font-mono text-[10px] text-[#71717A]">
                          {formatExactUtc(r.createdAt)}
                        </div>
                      </td>
                      <td className="px-4 py-3">
                        <span
                          className={`inline-flex rounded-full px-2.5 py-0.5 text-xs font-bold ${
                            r.status === 'OPEN'
                              ? 'bg-amber-50 text-amber-800'
                              : r.status === 'RESOLVED'
                                ? 'bg-emerald-50 text-emerald-700'
                                : 'bg-zinc-100 text-zinc-700'
                          }`}
                        >
                          {r.status}
                        </span>
                      </td>
                      <td className="px-4 py-3 text-right">
                        <div className="flex justify-end gap-1.5">
                          {canInspectProperty && (
                            <button
                              type="button"
                              onClick={() => onReviewProperty(r.propertyId)}
                              className="inline-flex items-center gap-1 rounded-lg border border-[#E4E4E7] bg-white px-2.5 py-1.5 text-xs font-semibold text-[#18181B] hover:border-[#D32F2F]"
                            >
                              <Eye className="h-3.5 w-3.5" />
                              Inspect
                            </button>
                          )}
                          {r.status === 'OPEN' && canModifyReports && (
                            <>
                              <button
                                type="button"
                                onClick={() => openResolveModal(r, 'RESOLVED')}
                                data-testid={`resolve-report-btn-${r.id}`}
                                className="inline-flex items-center gap-1 rounded-lg bg-[#D32F2F] px-2.5 py-1.5 text-xs font-semibold text-white hover:bg-[#B71C1C]"
                              >
                                <ShieldAlert className="h-3.5 w-3.5" />
                                Resolve
                              </button>
                              <button
                                type="button"
                                onClick={() => openResolveModal(r, 'DISMISSED')}
                                data-testid={`dismiss-report-btn-${r.id}`}
                                className="rounded-lg border border-[#E4E4E7] bg-white px-2.5 py-1.5 text-xs font-semibold text-[#52525B] hover:bg-[#F4F4F5]"
                              >
                                Dismiss
                              </button>
                            </>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))
                ) : (
                  <tr>
                    <td colSpan={7} className="px-6 py-12 text-center text-sm text-[#52525B]">
                      No property reports found for the selected status filter.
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

      {activeReport && (
        <div
          role="dialog"
          aria-modal="true"
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4"
        >
          <div className="max-h-[90vh] w-full max-w-md overflow-y-auto rounded-2xl border border-[#E4E4E7] bg-white p-6 shadow-xl">
            <div className="flex items-start justify-between">
              <div>
                <h3 className="text-lg font-bold text-[#18181B]">
                  {resolutionAction === 'RESOLVED' ? 'Resolve Property Report' : 'Dismiss Property Report'}
                </h3>
                <p className="mt-1 text-xs text-[#52525B]">
                  RPT-{activeReport.id} on PROP-{activeReport.propertyId} ({activeReport.reasonCategory})
                </p>
              </div>
              <button
                type="button"
                aria-label="Close modal"
                onClick={() => setActiveReport(null)}
                className="rounded-lg p-1 text-[#71717A] hover:bg-[#F4F4F5]"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <div className="mt-4 space-y-3">
              <div>
                <label htmlFor="report-resolution-note" className="block text-xs font-semibold text-[#18181B]">
                  Resolution Audit Note (Mandatory)
                </label>
                <textarea
                  id="report-resolution-note"
                  rows={3}
                  value={resolutionNote}
                  onChange={(e) => setResolutionNote(e.target.value)}
                  data-testid="report-resolution-note-input"
                  placeholder="Document investigation findings and moderation action..."
                  className="mt-1.5 w-full rounded-lg border border-[#E4E4E7] p-2.5 text-sm text-[#18181B] focus:border-[#D32F2F] focus:outline-none"
                />
              </div>

              {resolutionAction === 'RESOLVED' && (
                <label className="flex items-start gap-2.5 rounded-xl border border-red-200 bg-[#FFEBEE] p-3 text-xs text-[#B71C1C]">
                  <input
                    type="checkbox"
                    checked={suspendListing}
                    onChange={(e) => setSuspendListing(e.target.checked)}
                    data-testid="report-suspend-listing-checkbox"
                    className="mt-0.5 h-4 w-4 accent-[#D32F2F]"
                  />
                  <span>
                    <strong>Also suspend property listing (PROP-{activeReport.propertyId})</strong> — immediately removes listing from Android customer search while preserving all audit logs.
                  </span>
                </label>
              )}
            </div>

            {modalError && (
              <p role="alert" className="mt-2 text-xs font-semibold text-[#D32F2F]">
                {modalError}
              </p>
            )}

            <div className="mt-5 flex justify-end gap-2">
              <button
                type="button"
                disabled={isSaving}
                onClick={() => setActiveReport(null)}
                className="rounded-lg border border-[#E4E4E7] bg-white px-4 py-2 text-xs font-semibold text-[#18181B]"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={isSaving}
                onClick={() => void handleResolveSubmit()}
                data-testid="confirm-report-resolution-btn"
                className="rounded-lg bg-[#D32F2F] px-4 py-2 text-xs font-semibold text-white hover:bg-[#B71C1C] disabled:opacity-60"
              >
                {isSaving ? 'Saving...' : `Confirm ${resolutionAction}`}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
