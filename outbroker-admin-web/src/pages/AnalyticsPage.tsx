import { useCallback, useEffect, useState } from 'react';
import {
  AlertCircle,
  BarChart3,
  Building2,
  CheckCircle2,
  Compass,
  Flag,
  RefreshCw,
  Users,
} from 'lucide-react';
import { useAdminAuth } from '../context/AdminAuthContext';
import { adminGovernanceApi } from '../services/adminGovernanceApi';
import type { AdminAnalyticsData } from '../types/admin';

function BreakdownCard({
  title,
  entries,
  emptyMessage,
}: {
  title: string;
  entries: Array<[string, number]>;
  emptyMessage: string;
}) {
  const maxVal = Math.max(1, ...entries.map(([, v]) => v));
  return (
    <div className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs">
      <h3 className="text-sm font-bold uppercase tracking-wide text-[#18181B]">{title}</h3>
      {entries.length === 0 ? (
        <p className="mt-4 text-xs italic text-[#71717A]">{emptyMessage}</p>
      ) : (
        <div className="mt-4 space-y-3">
          {entries.map(([label, count]) => (
            <div key={label} className="space-y-1">
              <div className="flex items-center justify-between text-xs">
                <span className="font-semibold text-[#18181B]">{label.replace(/_/g, ' ')}</span>
                <span className="font-mono font-bold tabular-nums text-[#52525B]">{count}</span>
              </div>
              <div className="h-2 w-full overflow-hidden rounded-full bg-[#F4F4F5]">
                <div
                  className="h-full rounded-full bg-[#D32F2F]"
                  style={{ width: `${Math.max(4, Math.round((count / maxVal) * 100))}%` }}
                />
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}

export function AnalyticsPage({ refreshSignal }: { refreshSignal: number }) {
  const { accessToken } = useAdminAuth();
  const [analytics, setAnalytics] = useState<AdminAnalyticsData | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const loadAnalytics = useCallback(async () => {
    if (!accessToken) return;
    setIsLoading(true);
    setError(null);
    try {
      const res = await adminGovernanceApi.getAnalytics(accessToken);
      setAnalytics(res);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to fetch platform analytics.');
    } finally {
      setIsLoading(false);
    }
  }, [accessToken]);

  useEffect(() => {
    void loadAnalytics();
  }, [loadAnalytics, refreshSignal]);

  const sortEntries = (rec: Record<string, number> | undefined) =>
    Object.entries(rec ?? {}).sort((a, b) => b[1] - a[1]);

  return (
    <div className="space-y-5" data-testid="analytics-page">
      <section className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <span className="inline-flex items-center gap-1.5 rounded-full bg-[#FFEBEE] px-2.5 py-0.5 text-xs font-bold uppercase tracking-wide text-[#D32F2F]">
              <BarChart3 className="h-3.5 w-3.5" aria-hidden="true" />
              Live SQL Aggregations
            </span>
            <h2 className="mt-1 text-xl font-bold text-[#18181B]">Platform Analytics &amp; Verification Metrics</h2>
            <p className="text-xs text-[#52525B]">
              Real-time listing funnel, canonical 6-role distribution, moderation volume, and GPS geofence pass telemetry.
            </p>
          </div>
          <button
            type="button"
            onClick={() => void loadAnalytics()}
            disabled={isLoading}
            className="inline-flex items-center gap-1.5 rounded-lg border border-[#E4E4E7] bg-white px-3.5 py-2 text-xs font-semibold text-[#18181B] hover:border-[#D32F2F]"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${isLoading ? 'animate-spin' : ''}`} />
            Refresh Metrics
          </button>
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
            onClick={() => void loadAnalytics()}
            className="rounded-md bg-white px-2.5 py-1 text-xs font-semibold text-[#D32F2F]"
          >
            Retry
          </button>
        </div>
      )}

      {isLoading && !analytics ? (
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {Array.from({ length: 4 }).map((_, i) => (
            <div key={i} className="h-28 animate-pulse rounded-2xl bg-white border border-[#E4E4E7]" />
          ))}
        </div>
      ) : analytics ? (
        <>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <div className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs">
              <div className="flex items-center justify-between text-xs font-semibold text-[#52525B]">
                <span>Active Listings</span>
                <Building2 className="h-4 w-4 text-[#D32F2F]" />
              </div>
              <p className="mt-2 text-3xl font-extrabold tabular-nums text-[#18181B]" data-testid="analytics-active-listings">
                {analytics.totalActiveListings}
              </p>
              <p className="mt-1 text-xs text-[#71717A]">
                {analytics.pendingApproval} pending • {analytics.underReview} in review • {analytics.deletedListings} archived
              </p>
            </div>

            <div className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs">
              <div className="flex items-center justify-between text-xs font-semibold text-[#52525B]">
                <span>Approval Rate</span>
                <CheckCircle2 className="h-4 w-4 text-emerald-600" />
              </div>
              <p className="mt-2 text-3xl font-extrabold tabular-nums text-emerald-700" data-testid="analytics-approval-rate">
                {analytics.approvalRatePercent.toFixed(1)}%
              </p>
              <p className="mt-1 text-xs text-[#71717A]">
                {analytics.approvedListings} approved • {analytics.rejectedListings} rejected
              </p>
            </div>

            <div className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs">
              <div className="flex items-center justify-between text-xs font-semibold text-[#52525B]">
                <span>Registered Users</span>
                <Users className="h-4 w-4 text-[#D32F2F]" />
              </div>
              <p className="mt-2 text-3xl font-extrabold tabular-nums text-[#18181B]">
                {analytics.totalUsers}
              </p>
              <p className="mt-1 text-xs text-[#71717A]">
                {analytics.activeUsers} active • {analytics.suspendedUsers} suspended
              </p>
            </div>

            <div className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs">
              <div className="flex items-center justify-between text-xs font-semibold text-[#52525B]">
                <span>Abuse Reports</span>
                <Flag className="h-4 w-4 text-amber-600" />
              </div>
              <p className="mt-2 text-3xl font-extrabold tabular-nums text-[#18181B]">
                {analytics.openReports}
              </p>
              <p className="mt-1 text-xs text-[#71717A]">
                Open queue • {analytics.resolvedReports} resolved/dismissed
              </p>
            </div>
          </div>

          <div className="grid grid-cols-1 gap-5 lg:grid-cols-2">
            <BreakdownCard
              title="Users by Canonical Role (6 Roles)"
              entries={sortEntries(analytics.usersByRole)}
              emptyMessage="No users registered yet."
            />
            <BreakdownCard
              title="Active Listings by City"
              entries={sortEntries(analytics.listingsByCity)}
              emptyMessage="No active property listings yet."
            />
            <BreakdownCard
              title="Active Listings by Property Type"
              entries={sortEntries(analytics.listingsByType)}
              emptyMessage="No property type breakdown available yet."
            />
            <div className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs">
              <div className="flex items-center gap-2">
                <Compass className="h-4 w-4 text-[#D32F2F]" />
                <h3 className="text-sm font-bold uppercase tracking-wide text-[#18181B]">
                  GPS Geofence Telemetry &amp; Listing Purpose
                </h3>
              </div>
              <div className="mt-4 grid grid-cols-1 gap-4 sm:grid-cols-2">
                <div>
                  <h4 className="text-xs font-bold uppercase text-[#52525B]">By Purpose</h4>
                  {sortEntries(analytics.listingsByPurpose).length === 0 ? (
                    <p className="mt-2 text-xs italic text-[#71717A]">No data yet.</p>
                  ) : (
                    <ul className="mt-2 space-y-1.5 text-xs">
                      {sortEntries(analytics.listingsByPurpose).map(([k, v]) => (
                        <li key={k} className="flex justify-between rounded bg-[#F8F9FA] px-2.5 py-1.5">
                          <span className="font-semibold text-[#18181B]">{k}</span>
                          <span className="font-mono font-bold text-[#D32F2F]">{v}</span>
                        </li>
                      ))}
                    </ul>
                  )}
                </div>
                <div>
                  <h4 className="text-xs font-bold uppercase text-[#52525B]">GPS Scan Outcomes</h4>
                  {sortEntries(analytics.gpsVerificationsByResult).length === 0 ? (
                    <p className="mt-2 text-xs italic text-[#71717A]">No GPS scans recorded yet.</p>
                  ) : (
                    <ul className="mt-2 space-y-1.5 text-xs">
                      {sortEntries(analytics.gpsVerificationsByResult).map(([k, v]) => (
                        <li key={k} className="flex justify-between rounded bg-[#F8F9FA] px-2.5 py-1.5">
                          <span className="font-semibold text-[#18181B]">{k}</span>
                          <span className="font-mono font-bold text-[#18181B]">{v}</span>
                        </li>
                      ))}
                    </ul>
                  )}
                </div>
              </div>
            </div>
          </div>
        </>
      ) : null}
    </div>
  );
}
