import { useState } from 'react';
import {
  CheckCircle2,
  KeyRound,
  RefreshCw,
  Server,
  ShieldCheck,
  UserCheck,
} from 'lucide-react';
import { ADMIN_NAV_ITEMS } from '../config/navigation';
import { useAdminAuth } from '../context/AdminAuthContext';
import { getApiBaseUrl } from '../services/apiClient';
import type { AdminSectionId } from '../types/admin';

interface AdminDashboardOverviewProps {
  onNavigate: (section: AdminSectionId) => void;
}

export function AdminDashboardOverview({ onNavigate }: AdminDashboardOverviewProps) {
  const { admin, backendHealth, refreshProfile, recheckBackend } = useAdminAuth();
  const [statusNotice, setStatusNotice] = useState<string | null>(null);
  const [statusError, setStatusError] = useState<string | null>(null);
  const [isRefreshing, setIsRefreshing] = useState(false);

  const handleVerifySession = async () => {
    setIsRefreshing(true);
    setStatusNotice(null);
    setStatusError(null);
    try {
      const [profile] = await Promise.all([refreshProfile(), recheckBackend()]);
      setStatusNotice(`Session verified with Spring Boot for ${profile.email} (ROLE_${profile.role}).`);
    } catch (err) {
      setStatusError(err instanceof Error ? err.message : 'Unable to verify active session.');
    } finally {
      setIsRefreshing(false);
    }
  };

  return (
    <div className="space-y-6">
      {/* Hero Status Banner */}
      <section className="rounded-2xl border border-[#E4E4E7] bg-white p-6 shadow-xs">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <span className="inline-flex items-center gap-1.5 rounded-full bg-[#FFEBEE] px-3 py-1 text-xs font-bold uppercase tracking-wide text-[#D32F2F]">
              <ShieldCheck className="h-3.5 w-3.5" aria-hidden="true" />
              Module 1 Verified • Admin Session Active
            </span>
            <h2 className="mt-2 text-2xl font-bold text-[#18181B]">
              Welcome, {admin?.fullName}
            </h2>
            <p className="mt-1 text-sm text-[#52525B]">
              Authenticated exclusively on the standalone OUTBROKER Admin Web Dashboard via separated Spring Security <code className="font-mono text-xs font-semibold text-[#18181B]">ADMIN_WEB</code> JWT tokens.
            </p>
          </div>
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
            <h3 className="text-sm font-bold uppercase tracking-wide">Session Security</h3>
          </div>
          <ul className="mt-3 space-y-1.5 text-xs text-[#52525B]">
            <li>• Access token stored in React memory only (zero localStorage).</li>
            <li>• Customer Android app cannot invoke /api/v1/admin/** routes.</li>
            <li>• Login &amp; logout events recorded in admin_activity_logs.</li>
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
              <dt className="text-[#52525B]">Health</dt>
              <dd className="font-semibold text-emerald-700">
                {backendHealth?.status ?? 'CONNECTED'}
              </dd>
            </div>
          </dl>
        </div>
      </section>

      {/* Module-by-Module Delivery Board */}
      <section className="rounded-2xl border border-[#E4E4E7] bg-white p-6">
        <div className="mb-4">
          <h3 className="text-base font-bold text-[#18181B]">
            Admin Console Modules (All 11 Authenticated Workspaces)
          </h3>
          <p className="text-sm text-[#52525B]">
            Each section connects directly to the shared Spring Boot REST API and PostgreSQL database as modules are verified step by step.
          </p>
        </div>
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 xl:grid-cols-3">
          {ADMIN_NAV_ITEMS.filter((item) => item.id !== 'dashboard').map((item) => (
            <button
              key={item.id}
              type="button"
              onClick={() => onNavigate(item.id)}
              className="group rounded-xl border border-[#E4E4E7] bg-[#F8F9FA] p-4 text-left transition hover:border-[#D32F2F] hover:bg-white"
            >
              <div className="flex items-center justify-between gap-2">
                <span className="text-sm font-bold text-[#18181B] group-hover:text-[#D32F2F]">
                  {item.label}
                </span>
                <span className="rounded-full bg-white border border-[#E4E4E7] px-2 py-0.5 text-[10px] font-bold text-[#52525B]">
                  Module {item.moduleNumber}
                </span>
              </div>
              <p className="mt-1.5 line-clamp-2 text-xs text-[#52525B]">{item.summary}</p>
            </button>
          ))}
        </div>
      </section>
    </div>
  );
}
