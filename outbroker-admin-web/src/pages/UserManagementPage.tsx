import { useCallback, useEffect, useState } from 'react';
import {
  AlertCircle,
  Ban,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  RefreshCw,
  Search,
  ShieldAlert,
  UserCheck,
  Users,
  X,
} from 'lucide-react';
import { useAdminAuth } from '../context/AdminAuthContext';
import { useActiveOperationGuard } from '../context/AdminOperationGuardContext';
import { useIsMobileViewport } from '../hooks/useIsMobileViewport';
import { adminGovernanceApi } from '../services/adminGovernanceApi';
import type { AdminUserRow, CanonicalUserRole, PagedResponse } from '../types/admin';
import { formatAdminDate, formatExactUtc } from '../utils/dateFormat';

const CANONICAL_ROLES: Array<{ value: 'ALL' | CanonicalUserRole; label: string }> = [
  { value: 'ALL', label: 'All 6 Canonical Roles' },
  { value: 'TENANT', label: 'Tenant' },
  { value: 'BUYER', label: 'Buyer' },
  { value: 'OWNER', label: 'Owner' },
  { value: 'SELLER', label: 'Seller' },
  { value: 'BROKER', label: 'Broker' },
  { value: 'ADMIN', label: 'Administrator' },
];

export function UserManagementPage({ refreshSignal }: { refreshSignal: number }) {
  const { accessToken } = useAdminAuth();
  const isMobile = useIsMobileViewport();
  const [search, setSearch] = useState('');
  const [roleFilter, setRoleFilter] = useState<'ALL' | CanonicalUserRole>('ALL');
  const [statusFilter, setStatusFilter] = useState<'ALL' | 'ACTIVE' | 'SUSPENDED'>('ALL');
  const [page, setPage] = useState(0);
  const [data, setData] = useState<PagedResponse<AdminUserRow> | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [selectedUser, setSelectedUser] = useState<AdminUserRow | null>(null);
  const [targetStatus, setTargetStatus] = useState<'ACTIVE' | 'SUSPENDED'>('SUSPENDED');
  const [reason, setReason] = useState('');
  const [modalError, setModalError] = useState<string | null>(null);
  const [isSaving, setIsSaving] = useState(false);

  useActiveOperationGuard(selectedUser !== null || isSaving, 'User account moderation');

  const loadUsers = useCallback(async () => {
    if (!accessToken) return;
    setIsLoading(true);
    setError(null);
    try {
      const res = await adminGovernanceApi.listUsers(accessToken, {
        search,
        role: roleFilter,
        status: statusFilter,
        page,
        size: 15,
      });
      setData(res);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to load user directory.');
    } finally {
      setIsLoading(false);
    }
  }, [accessToken, search, roleFilter, statusFilter, page]);

  useEffect(() => {
    void loadUsers();
  }, [loadUsers, refreshSignal]);

  const openStatusModal = (user: AdminUserRow, next: 'ACTIVE' | 'SUSPENDED') => {
    setSelectedUser(user);
    setTargetStatus(next);
    setReason('');
    setModalError(null);
  };

  const handleConfirmStatus = async () => {
    if (!accessToken || !selectedUser) return;
    const trimmed = reason.trim();
    if (trimmed.length < 5) {
      setModalError('Please enter a clear audit reason (minimum 5 characters).');
      return;
    }
    setIsSaving(true);
    setModalError(null);
    setNotice(null);
    try {
      const updated = await adminGovernanceApi.updateUserStatus(
        accessToken,
        selectedUser.id,
        targetStatus,
        trimmed
      );
      setNotice(
        `Account UID-${updated.id} (${updated.email}) updated to ${updated.status}. All tokens revoked if suspended.`
      );
      setSelectedUser(null);
      await loadUsers();
    } catch (err) {
      setModalError(err instanceof Error ? err.message : 'Unable to update user status.');
    } finally {
      setIsSaving(false);
    }
  };

  const rows = data?.content ?? [];
  const totalPages = Math.max(1, data?.totalPages ?? 1);
  const totalElements = data?.totalElements ?? 0;

  return (
    <div className="space-y-5" data-testid="user-management-page">
      <section className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <span className="inline-flex items-center gap-1.5 rounded-full bg-[#FFEBEE] px-2.5 py-0.5 text-xs font-bold uppercase tracking-wide text-[#D32F2F]">
              <Users className="h-3.5 w-3.5" aria-hidden="true" />
              User Directory &amp; Role Governance
            </span>
            <h2 className="mt-1 text-xl font-bold text-[#18181B]">Users &amp; Account Moderation</h2>
            <p className="text-xs text-[#52525B]">
              {totalElements} registered account{totalElements === 1 ? '' : 's'} across TENANT, BUYER, OWNER, SELLER, BROKER, and single ADMIN.
            </p>
          </div>
          <button
            type="button"
            onClick={() => void loadUsers()}
            disabled={isLoading}
            data-testid="users-refresh-btn"
            className="inline-flex items-center gap-1.5 rounded-lg border border-[#E4E4E7] bg-white px-3.5 py-2 text-xs font-semibold text-[#18181B] hover:border-[#D32F2F] hover:text-[#D32F2F] disabled:opacity-60"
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
              data-testid="users-search-input"
              placeholder="Search name, email, phone, or city..."
              className="w-full rounded-lg border border-[#E4E4E7] bg-white py-2 pl-9 pr-3 text-sm text-[#18181B] placeholder:text-[#A1A1AA] focus:border-[#D32F2F] focus:outline-none focus:ring-2 focus:ring-[#D32F2F]/15"
            />
          </div>

          <select
            aria-label="Filter users by role"
            value={roleFilter}
            onChange={(e) => {
              setRoleFilter(e.target.value as 'ALL' | CanonicalUserRole);
              setPage(0);
            }}
            data-testid="users-role-filter"
            className="rounded-lg border border-[#E4E4E7] bg-white px-3 py-2 text-sm text-[#18181B] focus:border-[#D32F2F] focus:outline-none"
          >
            {CANONICAL_ROLES.map((opt) => (
              <option key={opt.value} value={opt.value}>
                {opt.label}
              </option>
            ))}
          </select>

          <select
            aria-label="Filter users by account status"
            value={statusFilter}
            onChange={(e) => {
              setStatusFilter(e.target.value as 'ALL' | 'ACTIVE' | 'SUSPENDED');
              setPage(0);
            }}
            data-testid="users-status-filter"
            className="rounded-lg border border-[#E4E4E7] bg-white px-3 py-2 text-sm text-[#18181B] focus:border-[#D32F2F] focus:outline-none"
          >
            <option value="ALL">All Statuses</option>
            <option value="ACTIVE">Active</option>
            <option value="SUSPENDED">Suspended</option>
          </select>
        </div>

        {notice && (
          <div
            role="status"
            data-testid="users-status-notice"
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
            onClick={() => void loadUsers()}
            className="rounded-md bg-white px-2.5 py-1 text-xs font-semibold text-[#D32F2F]"
          >
            Retry
          </button>
        </div>
      )}

      <section className="overflow-hidden rounded-2xl border border-[#E4E4E7] bg-white shadow-xs">
        {isMobile ? (
          <div className="divide-y divide-[#E4E4E7]" data-testid="users-mobile-cards">
            {isLoading ? (
              <div className="space-y-3 p-4">
                {Array.from({ length: 3 }).map((_, i) => (
                  <div key={i} className="h-28 animate-pulse rounded-xl bg-[#F4F4F5]" />
                ))}
              </div>
            ) : rows.length > 0 ? (
              rows.map((u) => {
                const isAdminRow = u.role.toUpperCase() === 'ADMIN';
                const isSuspended = u.status.toUpperCase() === 'SUSPENDED';
                return (
                  <article key={u.id} className="space-y-3 p-4">
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0">
                        <div className="flex items-center gap-1.5">
                          <span className="font-mono text-xs font-bold text-[#52525B]">UID-{u.id}</span>
                          <span
                            className={`inline-flex rounded-full px-2 py-0.5 text-[11px] font-bold ${
                              isAdminRow
                                ? 'bg-[#FFEBEE] text-[#D32F2F]'
                                : 'bg-[#F4F4F5] text-[#18181B]'
                            }`}
                          >
                            {u.role}
                          </span>
                        </div>
                        <h3 className="mt-0.5 truncate text-sm font-bold text-[#18181B]">{u.fullName}</h3>
                        <p className="truncate text-xs text-[#52525B]">{u.email}</p>
                        <p className="text-xs text-[#71717A]">
                          {u.phone} • {u.city || '—'}
                        </p>
                      </div>
                      <span
                        className={`shrink-0 inline-flex rounded-full px-2.5 py-0.5 text-xs font-bold ${
                          isSuspended
                            ? 'bg-[#FFEBEE] text-[#B71C1C]'
                            : 'bg-emerald-50 text-emerald-700'
                        }`}
                      >
                        {u.status}
                      </span>
                    </div>

                    <div className="flex items-center justify-between rounded-xl bg-[#F8F9FA] px-3 py-2 text-[11px] text-[#52525B]">
                      <span>
                        {u.emailVerified ? 'Email ✓' : 'Email ○'} • {u.phoneVerified ? 'Phone ✓' : 'Phone ○'}
                      </span>
                      <span className="font-mono text-[10px]">{formatExactUtc(u.createdAt)}</span>
                    </div>

                    {isAdminRow ? (
                      <div
                        data-testid={`admin-protected-badge-${u.id}`}
                        className="inline-flex min-h-[40px] w-full items-center justify-center gap-1.5 rounded-lg border border-[#E4E4E7] bg-[#F8F9FA] px-3 py-2 text-xs font-semibold text-[#71717A]"
                      >
                        <ShieldAlert className="h-3.5 w-3.5 text-[#D32F2F]" />
                        Protected Admin
                      </div>
                    ) : isSuspended ? (
                      <button
                        type="button"
                        onClick={() => openStatusModal(u, 'ACTIVE')}
                        data-testid={`activate-user-btn-${u.id}`}
                        className="inline-flex min-h-[44px] w-full items-center justify-center gap-1.5 rounded-lg bg-emerald-600 px-3 py-2 text-xs font-semibold text-white hover:bg-emerald-700"
                      >
                        <UserCheck className="h-4 w-4" />
                        Reactivate Account
                      </button>
                    ) : (
                      <button
                        type="button"
                        onClick={() => openStatusModal(u, 'SUSPENDED')}
                        data-testid={`suspend-user-btn-${u.id}`}
                        className="inline-flex min-h-[44px] w-full items-center justify-center gap-1.5 rounded-lg border border-red-200 bg-[#FFEBEE] px-3 py-2 text-xs font-semibold text-[#B71C1C] hover:bg-red-100"
                      >
                        <Ban className="h-4 w-4" />
                        Suspend Account
                      </button>
                    )}
                  </article>
                );
              })
            ) : (
              <div className="px-6 py-12 text-center text-sm text-[#52525B]">
                No user accounts matched the selected filters.
              </div>
            )}
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[920px] border-collapse text-left text-sm" data-testid="users-table">
              <thead>
                <tr className="border-b border-[#E4E4E7] bg-[#F8F9FA] text-[11px] font-bold uppercase tracking-wider text-[#52525B]">
                  <th className="px-4 py-3">User ID</th>
                  <th className="px-4 py-3">Name &amp; Contact</th>
                  <th className="px-4 py-3">Role</th>
                  <th className="px-4 py-3">City</th>
                  <th className="px-4 py-3">Verification</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3">Joined (UTC)</th>
                  <th className="px-4 py-3 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[#E4E4E7]">
                {isLoading ? (
                  Array.from({ length: 4 }).map((_, i) => (
                    <tr key={i}>
                      <td colSpan={8} className="px-4 py-3.5">
                        <div className="h-5 w-full animate-pulse rounded bg-[#F4F4F5]" />
                      </td>
                    </tr>
                  ))
                ) : rows.length > 0 ? (
                  rows.map((u) => {
                    const isAdminRow = u.role.toUpperCase() === 'ADMIN';
                    const isSuspended = u.status.toUpperCase() === 'SUSPENDED';
                    return (
                      <tr key={u.id} className="hover:bg-[#F8F9FA]">
                        <td className="px-4 py-3 font-mono text-xs font-bold text-[#18181B]">
                          UID-{u.id}
                        </td>
                        <td className="px-4 py-3">
                          <div className="font-semibold text-[#18181B]">{u.fullName}</div>
                          <div className="text-xs text-[#52525B]">
                            {u.email} • {u.phone}
                          </div>
                        </td>
                        <td className="px-4 py-3">
                          <span
                            className={`inline-flex rounded-full px-2.5 py-0.5 text-xs font-bold ${
                              isAdminRow
                                ? 'bg-[#FFEBEE] text-[#D32F2F]'
                                : 'bg-[#F4F4F5] text-[#18181B]'
                            }`}
                          >
                            {u.role}
                          </span>
                        </td>
                        <td className="px-4 py-3 text-xs text-[#3F3F46]">{u.city || '—'}</td>
                        <td className="px-4 py-3 text-xs text-[#52525B]">
                          {u.emailVerified ? 'Email ✓' : 'Email ○'} •{' '}
                          {u.phoneVerified ? 'Phone ✓' : 'Phone ○'}
                        </td>
                        <td className="px-4 py-3">
                          <span
                            className={`inline-flex rounded-full px-2.5 py-0.5 text-xs font-bold ${
                              isSuspended
                                ? 'bg-[#FFEBEE] text-[#B71C1C]'
                                : 'bg-emerald-50 text-emerald-700'
                            }`}
                          >
                            {u.status}
                          </span>
                        </td>
                        <td className="px-4 py-3 text-xs tabular-nums text-[#52525B]">
                          <div>{formatAdminDate(u.createdAt)}</div>
                          <div className="font-mono text-[10px] text-[#71717A]">
                            {formatExactUtc(u.createdAt)}
                          </div>
                        </td>
                        <td className="px-4 py-3 text-right">
                          {isAdminRow ? (
                            <span
                              data-testid={`admin-protected-badge-${u.id}`}
                              className="inline-flex items-center gap-1 rounded-lg border border-[#E4E4E7] bg-[#F8F9FA] px-2.5 py-1 text-xs font-semibold text-[#71717A]"
                            >
                              <ShieldAlert className="h-3.5 w-3.5 text-[#D32F2F]" />
                              Protected Admin
                            </span>
                          ) : isSuspended ? (
                            <button
                              type="button"
                              onClick={() => openStatusModal(u, 'ACTIVE')}
                              data-testid={`activate-user-btn-${u.id}`}
                              className="inline-flex items-center gap-1.5 rounded-lg bg-emerald-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-emerald-700"
                            >
                              <UserCheck className="h-3.5 w-3.5" />
                              Reactivate
                            </button>
                          ) : (
                            <button
                              type="button"
                              onClick={() => openStatusModal(u, 'SUSPENDED')}
                              data-testid={`suspend-user-btn-${u.id}`}
                              className="inline-flex items-center gap-1.5 rounded-lg border border-red-200 bg-[#FFEBEE] px-3 py-1.5 text-xs font-semibold text-[#B71C1C] hover:bg-red-100"
                            >
                              <Ban className="h-3.5 w-3.5" />
                              Suspend
                            </button>
                          )}
                        </td>
                      </tr>
                    );
                  })
                ) : (
                  <tr>
                    <td colSpan={8} className="px-6 py-12 text-center text-sm text-[#52525B]">
                      No user accounts matched the selected filters.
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

      {selectedUser && (
        <div
          role="dialog"
          aria-modal="true"
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4"
        >
          <div className="max-h-[90vh] w-full max-w-md overflow-y-auto rounded-2xl border border-[#E4E4E7] bg-white p-6 shadow-xl">
            <div className="flex items-start justify-between gap-2">
              <div>
                <h3 className="text-lg font-bold text-[#18181B]">
                  {targetStatus === 'SUSPENDED' ? 'Suspend User Account' : 'Reactivate User Account'}
                </h3>
                <p className="mt-1 text-xs text-[#52525B]">
                  Target: <strong>{selectedUser.fullName}</strong> ({selectedUser.email},{' '}
                  {selectedUser.role}).{' '}
                  {targetStatus === 'SUSPENDED'
                    ? 'Active refresh tokens will be revoked immediately.'
                    : 'User will be able to sign in again.'}
                </p>
              </div>
              <button
                type="button"
                aria-label="Close modal"
                onClick={() => setSelectedUser(null)}
                className="rounded-lg p-1 text-[#71717A] hover:bg-[#F4F4F5]"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <div className="mt-4">
              <label htmlFor="user-status-reason" className="block text-xs font-semibold text-[#18181B]">
                Audit Reason (Mandatory)
              </label>
              <textarea
                id="user-status-reason"
                rows={3}
                value={reason}
                onChange={(e) => setReason(e.target.value)}
                data-testid="user-status-reason-input"
                placeholder="Explain why this account status is changing (min 5 chars)..."
                className="mt-1.5 w-full rounded-lg border border-[#E4E4E7] p-2.5 text-sm text-[#18181B] focus:border-[#D32F2F] focus:outline-none"
              />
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
                onClick={() => setSelectedUser(null)}
                className="rounded-lg border border-[#E4E4E7] bg-white px-4 py-2 text-xs font-semibold text-[#18181B]"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={isSaving}
                onClick={() => void handleConfirmStatus()}
                data-testid="confirm-user-status-btn"
                className={`rounded-lg px-4 py-2 text-xs font-semibold text-white disabled:opacity-60 ${
                  targetStatus === 'SUSPENDED'
                    ? 'bg-[#D32F2F] hover:bg-[#B71C1C]'
                    : 'bg-emerald-600 hover:bg-emerald-700'
                }`}
              >
                {isSaving
                  ? 'Saving...'
                  : targetStatus === 'SUSPENDED'
                    ? 'Confirm Suspension'
                    : 'Confirm Reactivation'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
