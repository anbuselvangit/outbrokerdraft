import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  Clock,
  History,
  KeyRound,
  Lock,
  Plus,
  RefreshCw,
  Search,
  ShieldAlert,
  ShieldCheck,
  Trash2,
  UserCheck,
  UserPlus,
  UserX,
  X,
} from 'lucide-react';
import { useAdminAuth } from '../context/AdminAuthContext';
import { useActiveOperationGuard } from '../context/AdminOperationGuardContext';
import { adminModeratorApi } from '../services/adminModeratorApi';
import type {
  EffectiveModulePermission,
  ModeratorDetail,
  ModeratorSummary,
  PermissionModuleItem,
} from '../types/admin';

interface ModeratorManagementPageProps {
  refreshSignal?: number;
}

interface ModuleDraft {
  canRead: boolean;
  canWrite: boolean;
  canCreate: boolean;
  canEdit: boolean;
  canModify: boolean;
  canDelete: boolean;
  durationMode: 'PERMANENT' | 'TEMPORARY';
  durationHours: string;
  reason: string;
}

function formatDateTime(iso?: string | null): string {
  if (!iso) return '—';
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? iso : d.toLocaleString();
}

export function ModeratorManagementPage({ refreshSignal = 0 }: ModeratorManagementPageProps) {
  const { accessToken, isAdmin } = useAdminAuth();

  const [modules, setModules] = useState<PermissionModuleItem[]>([]);
  const [moderators, setModerators] = useState<ModeratorSummary[]>([]);
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [detail, setDetail] = useState<ModeratorDetail | null>(null);

  const [search, setSearch] = useState('');
  const [loadingList, setLoadingList] = useState(true);
  const [loadingDetail, setLoadingDetail] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  // Create Moderator Modal
  const [showCreateModal, setShowCreateModal] = useState(false);
  const [newFullName, setNewFullName] = useState('');
  const [newEmail, setNewEmail] = useState('');
  const [newPhone, setNewPhone] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [newCity, setNewCity] = useState('Bengaluru');
  const [newInitialModules, setNewInitialModules] = useState<string[]>(['VERIFICATION_REVIEW']);
  const [newCreateReason, setNewCreateReason] = useState('');
  const [isCreating, setIsCreating] = useState(false);
  const [createError, setCreateError] = useState<string | null>(null);

  // Assign READ-ONLY modules state
  const [selectedAssignModules, setSelectedAssignModules] = useState<string[]>([]);
  const [assignReason, setAssignReason] = useState('');
  const [isAssigning, setIsAssigning] = useState(false);

  // Edit single module permissions modal
  const [editingModule, setEditingModule] = useState<PermissionModuleItem | null>(null);
  const [draft, setDraft] = useState<ModuleDraft>({
    canRead: true,
    canWrite: false,
    canCreate: false,
    canEdit: false,
    canModify: false,
    canDelete: false,
    durationMode: 'PERMANENT',
    durationHours: '24',
    reason: '',
  });
  const [isSavingPerm, setIsSavingPerm] = useState(false);
  const [permModalError, setPermModalError] = useState<string | null>(null);

  // Status toggle / Revoke confirmation state
  const [statusReason, setStatusReason] = useState('');
  const [isUpdatingStatus, setIsUpdatingStatus] = useState(false);

  useActiveOperationGuard(
    showCreateModal || editingModule !== null || isSavingPerm || isCreating,
    'Moderator permission management'
  );

  const grantableModules = useMemo(
    () => modules.filter((m) => m.allowModeratorGrant),
    [modules]
  );

  const adminOnlyModules = useMemo(
    () => modules.filter((m) => !m.allowModeratorGrant),
    [modules]
  );

  const loadList = useCallback(async () => {
    if (!accessToken || !isAdmin) return;
    setLoadingList(true);
    setError(null);
    try {
      const [mods, modList] = await Promise.all([
        adminModeratorApi.listPermissionModules(accessToken),
        adminModeratorApi.listModerators(accessToken, search),
      ]);
      setModules(mods);
      setModerators(modList);
      setSelectedId((prev) => {
        if (prev && modList.some((m) => m.id === prev)) return prev;
        return modList.length > 0 ? modList[0].id : null;
      });
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to load moderators.');
    } finally {
      setLoadingList(false);
    }
  }, [accessToken, isAdmin, search]);

  const loadDetail = useCallback(
    async (moderatorId: number) => {
      if (!accessToken || !isAdmin) return;
      setLoadingDetail(true);
      try {
        const res = await adminModeratorApi.getModeratorDetail(accessToken, moderatorId);
        setDetail(res);
      } catch (err) {
        setError(err instanceof Error ? err.message : 'Unable to load moderator details.');
        setDetail(null);
      } finally {
        setLoadingDetail(false);
      }
    },
    [accessToken, isAdmin]
  );

  useEffect(() => {
    void loadList();
  }, [loadList, refreshSignal]);

  useEffect(() => {
    if (selectedId !== null) {
      void loadDetail(selectedId);
    } else {
      setDetail(null);
    }
  }, [selectedId, loadDetail]);

  if (!isAdmin) {
    return (
      <div
        role="alert"
        data-testid="moderator-mgmt-admin-only"
        className="rounded-2xl border border-red-200 bg-red-50 p-6 text-sm text-red-800"
      >
        Moderator Management is restricted exclusively to the single designated Administrator.
      </div>
    );
  }

  const handleCreateModerator = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!accessToken) return;
    setCreateError(null);
    if (!newFullName.trim() || !newEmail.trim() || !newPhone.trim() || newPassword.length < 10) {
      setCreateError('Full name, email, phone, and a password of at least 10 characters are required.');
      return;
    }
    setIsCreating(true);
    try {
      const created = await adminModeratorApi.createModerator(accessToken, {
        fullName: newFullName.trim(),
        email: newEmail.trim(),
        phone: newPhone.trim(),
        password: newPassword,
        city: newCity.trim() || 'Bengaluru',
        initialReadModules: newInitialModules,
        reason: newCreateReason.trim() || 'Provisioned moderator with initial read-only module access.',
      });
      setShowCreateModal(false);
      setNewFullName('');
      setNewEmail('');
      setNewPhone('');
      setNewPassword('');
      setNewCreateReason('');
      setNotice(`Moderator account ${created.email} provisioned with READ-ONLY initial access.`);
      await loadList();
      setSelectedId(created.id);
      setDetail(created);
    } catch (err) {
      setCreateError(err instanceof Error ? err.message : 'Unable to create moderator.');
    } finally {
      setIsCreating(false);
    }
  };

  const handleToggleModeratorStatus = async () => {
    if (!accessToken || !detail) return;
    const nextStatus = detail.status === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE';
    const trimmed = statusReason.trim();
    if (trimmed.length < 5) {
      setError('Enter an audit reason (min 5 characters) before changing moderator status.');
      return;
    }
    setIsUpdatingStatus(true);
    setError(null);
    setNotice(null);
    try {
      const updated = await adminModeratorApi.updateModeratorStatus(
        accessToken,
        detail.id,
        nextStatus,
        trimmed
      );
      setDetail(updated);
      setStatusReason('');
      setNotice(
        `Moderator ${updated.email} is now ${updated.status}.${
          nextStatus === 'SUSPENDED' ? ' Active sessions have been invalidated.' : ''
        }`
      );
      await loadList();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to update moderator status.');
    } finally {
      setIsUpdatingStatus(false);
    }
  };

  const handleAssignReadOnlyModules = async () => {
    if (!accessToken || !detail || selectedAssignModules.length === 0) return;
    setIsAssigning(true);
    setError(null);
    setNotice(null);
    try {
      await adminModeratorApi.assignReadOnlyModules(
        accessToken,
        detail.id,
        selectedAssignModules,
        assignReason.trim() || 'Assigned default READ-ONLY module access.'
      );
      setSelectedAssignModules([]);
      setAssignReason('');
      setNotice('Assigned selected modules in READ-ONLY mode (all write flags OFF).');
      await Promise.all([loadDetail(detail.id), loadList()]);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to assign modules.');
    } finally {
      setIsAssigning(false);
    }
  };

  const openEditModuleModal = (mod: PermissionModuleItem, existing?: EffectiveModulePermission) => {
    setEditingModule(mod);
    setPermModalError(null);
    setDraft({
      canRead: existing ? existing.canRead : true,
      canWrite: existing ? existing.canWrite : false,
      canCreate: existing ? existing.canCreate : false,
      canEdit: existing ? existing.canEdit : false,
      canModify: existing ? existing.canModify : false,
      canDelete: existing ? existing.canDelete : false,
      durationMode: existing?.expiresAt ? 'TEMPORARY' : 'PERMANENT',
      durationHours: '24',
      reason: '',
    });
  };

  const handleSaveModulePermission = async () => {
    if (!accessToken || !detail || !editingModule) return;
    setPermModalError(null);
    const trimmedReason = draft.reason.trim();
    if (trimmedReason.length < 5) {
      setPermModalError('Please enter a brief audit reason (min 5 characters).');
      return;
    }
    let durationHours: number | null = null;
    if (draft.durationMode === 'TEMPORARY') {
      const parsed = Number(draft.durationHours);
      if (!Number.isFinite(parsed) || parsed < 1 || parsed > 720) {
        setPermModalError('Temporary duration must be between 1 and 720 hours.');
        return;
      }
      durationHours = Math.round(parsed);
    }
    setIsSavingPerm(true);
    try {
      await adminModeratorApi.updateModeratorModulePermission(
        accessToken,
        detail.id,
        editingModule.moduleKey,
        {
          canRead: draft.canRead,
          canWrite: draft.canWrite,
          canCreate: draft.canCreate,
          canEdit: draft.canEdit,
          canModify: draft.canModify,
          canDelete: draft.canDelete,
          durationHours,
          reason: trimmedReason,
        }
      );
      setEditingModule(null);
      setNotice(`Updated permissions for ${editingModule.displayName} on ${detail.email}.`);
      await Promise.all([loadDetail(detail.id), loadList()]);
    } catch (err) {
      setPermModalError(err instanceof Error ? err.message : 'Failed to save module permissions.');
    } finally {
      setIsSavingPerm(false);
    }
  };

  const handleRevokeModule = async (moduleKey: string) => {
    if (!accessToken || !detail) return;
    setError(null);
    setNotice(null);
    try {
      await adminModeratorApi.revokeModeratorModulePermission(
        accessToken,
        detail.id,
        moduleKey,
        `Administrator immediately revoked access to ${moduleKey}.`
      );
      setNotice(`Immediately revoked ${moduleKey} permission from ${detail.email}.`);
      await Promise.all([loadDetail(detail.id), loadList()]);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to revoke module permission.');
    }
  };

  const handleRevokeAll = async () => {
    if (!accessToken || !detail) return;
    setError(null);
    setNotice(null);
    try {
      await adminModeratorApi.revokeAllModeratorPermissions(
        accessToken,
        detail.id,
        'Administrator revoked all module permissions.'
      );
      setNotice(`All module permissions revoked immediately for ${detail.email}.`);
      await Promise.all([loadDetail(detail.id), loadList()]);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to revoke all permissions.');
    }
  };

  const permissionByModule = useMemo(() => {
    const map = new Map<string, EffectiveModulePermission>();
    for (const p of detail?.permissions ?? []) {
      map.set(p.moduleKey.toUpperCase(), p);
    }
    return map;
  }, [detail]);

  const unassignedGrantableModules = useMemo(
    () => grantableModules.filter((m) => !permissionByModule.has(m.moduleKey.toUpperCase())),
    [grantableModules, permissionByModule]
  );

  return (
    <div className="space-y-5" data-testid="moderator-management-page">
      {/* Header Banner */}
      <section className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <span className="inline-flex items-center gap-1.5 rounded-full bg-[#FFEBEE] px-2.5 py-0.5 text-xs font-bold uppercase tracking-wide text-[#D32F2F]">
              <KeyRound className="h-3.5 w-3.5" aria-hidden="true" />
              ADMIN-Exclusive Dynamic RBAC
            </span>
            <h2 className="mt-1 text-xl font-bold text-[#18181B]">Moderator Management</h2>
            <p className="text-xs text-[#52525B]">
              Create independent MODERATOR accounts, assign READ-ONLY modules, and dynamically grant or revoke granular Read / Write / Create / Edit / Modify / Delete flags.
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => void loadList()}
              disabled={loadingList}
              className="inline-flex min-h-[42px] items-center gap-1.5 rounded-lg border border-[#E4E4E7] bg-white px-3.5 py-2 text-xs font-semibold text-[#18181B] hover:border-[#D32F2F]"
            >
              <RefreshCw className={`h-3.5 w-3.5 ${loadingList ? 'animate-spin' : ''}`} />
              Refresh
            </button>
            <button
              type="button"
              onClick={() => {
                setCreateError(null);
                setShowCreateModal(true);
              }}
              data-testid="open-create-moderator-btn"
              className="inline-flex min-h-[42px] items-center gap-1.5 rounded-lg bg-[#D32F2F] px-4 py-2 text-xs font-semibold text-white hover:bg-[#B71C1C]"
            >
              <UserPlus className="h-4 w-4" aria-hidden="true" />
              Create Moderator
            </button>
          </div>
        </div>

        {/* Non-delegable Admin Authority Guarantee */}
        <div className="mt-4 flex items-start gap-2.5 rounded-xl border border-amber-200 bg-amber-50/80 px-4 py-3 text-xs text-amber-900">
          <Lock className="mt-0.5 h-4 w-4 shrink-0 text-amber-700" aria-hidden="true" />
          <p>
            <strong>Strict Single-ADMIN Boundary:</strong> Property approval/rejection, live verification approval/rejection, document verification/rejection, User Management, Moderator Management, and System Settings are permanently locked to the single designated <strong>ADMIN</strong>. No moderator permission combination can grant approval rights, and <code>WRITE</code> never automatically implies <code>CREATE</code>, <code>EDIT</code>, <code>MODIFY</code>, or <code>DELETE</code>.
          </p>
        </div>

        {notice && (
          <div
            role="status"
            data-testid="moderator-mgmt-notice"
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

      {/* Master-Detail Grid */}
      <div className="grid grid-cols-1 gap-5 lg:grid-cols-12">
        {/* Left Moderator Directory */}
        <section className="lg:col-span-4 space-y-3 rounded-2xl border border-[#E4E4E7] bg-white p-4">
          <div className="relative">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-[#71717A]" />
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Search moderator name or email..."
              data-testid="moderator-search-input"
              className="w-full rounded-lg border border-[#E4E4E7] bg-[#F8F9FA] py-2 pl-9 pr-3 text-xs text-[#18181B] focus:border-[#D32F2F] focus:bg-white focus:outline-none"
            />
          </div>

          {loadingList ? (
            <div className="py-10 text-center text-xs text-[#71717A]">Loading moderators...</div>
          ) : moderators.length === 0 ? (
            <div
              className="py-10 text-center text-xs text-[#71717A]"
              data-testid="moderator-empty-list"
            >
              No moderator accounts created yet. Click <strong>Create Moderator</strong> to provision one.
            </div>
          ) : (
            <ul className="space-y-2" data-testid="moderator-list">
              {moderators.map((mod) => {
                const selected = mod.id === selectedId;
                return (
                  <li key={mod.id}>
                    <button
                      type="button"
                      onClick={() => setSelectedId(mod.id)}
                      data-testid={`moderator-row-${mod.id}`}
                      className={`w-full rounded-xl border p-3 text-left transition ${
                        selected
                          ? 'border-[#D32F2F] bg-[#FFF5F5]'
                          : 'border-[#E4E4E7] bg-white hover:bg-[#FAFAFA]'
                      }`}
                    >
                      <div className="flex items-start justify-between gap-2">
                        <div className="min-w-0">
                          <p className="truncate text-sm font-bold text-[#18181B]">{mod.fullName}</p>
                          <p className="truncate text-xs text-[#52525B]">{mod.email}</p>
                        </div>
                        <span
                          className={`shrink-0 rounded-full px-2 py-0.5 text-[10px] font-bold uppercase ${
                            mod.status === 'ACTIVE'
                              ? 'bg-emerald-50 text-emerald-700'
                              : 'bg-red-50 text-red-700'
                          }`}
                        >
                          {mod.status}
                        </span>
                      </div>
                      <div className="mt-2 flex flex-wrap items-center gap-2 text-[11px] text-[#52525B]">
                        <span className="rounded bg-[#F4F4F5] px-1.5 py-0.5 font-semibold text-[#18181B]">
                          {mod.activeModuleCount} module{mod.activeModuleCount === 1 ? '' : 's'}
                        </span>
                        {mod.pendingRequestCount > 0 && (
                          <span className="rounded bg-amber-100 px-1.5 py-0.5 font-semibold text-amber-800">
                            {mod.pendingRequestCount} pending request
                          </span>
                        )}
                        <span className="text-[10px] text-[#71717A]">v{mod.permissionVersion}</span>
                      </div>
                    </button>
                  </li>
                );
              })}
            </ul>
          )}
        </section>

        {/* Right Detail & Permission Matrix */}
        <section className="lg:col-span-8">
          {!detail ? (
            <div className="rounded-2xl border border-[#E4E4E7] bg-white p-10 text-center text-sm text-[#71717A]">
              {loadingDetail
                ? 'Loading moderator permission profile...'
                : 'Select a moderator account to manage module access, granular flags, and audit logs.'}
            </div>
          ) : (
            <div className="space-y-5 rounded-2xl border border-[#E4E4E7] bg-white p-5">
              {/* Profile Header + Status Toggle */}
              <div className="flex flex-col gap-3 border-b border-[#E4E4E7] pb-4 sm:flex-row sm:items-start sm:justify-between">
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="rounded bg-[#18181B] px-2 py-0.5 text-[10px] font-bold uppercase text-white">
                      MODERATOR
                    </span>
                    <span
                      data-testid="selected-moderator-status"
                      className={`rounded-full px-2.5 py-0.5 text-[11px] font-bold ${
                        detail.status === 'ACTIVE'
                          ? 'bg-emerald-50 text-emerald-700'
                          : 'bg-red-50 text-red-700'
                      }`}
                    >
                      {detail.status}
                    </span>
                    <span className="text-xs text-[#71717A]">
                      Permission Version #{detail.permissionVersion}
                    </span>
                  </div>
                  <h3 className="mt-1 text-lg font-bold text-[#18181B]">{detail.fullName}</h3>
                  <p className="text-xs text-[#52525B]">
                    {detail.email} · {detail.phone} · {detail.city}
                  </p>
                </div>

                <div className="flex flex-col gap-2 sm:items-end">
                  <div className="flex items-center gap-2">
                    <input
                      type="text"
                      value={statusReason}
                      onChange={(e) => setStatusReason(e.target.value)}
                      placeholder="Audit reason (min 5 chars)..."
                      data-testid="moderator-status-reason"
                      className="rounded-lg border border-[#E4E4E7] px-2.5 py-1.5 text-xs text-[#18181B] focus:border-[#D32F2F] focus:outline-none"
                    />
                    <button
                      type="button"
                      disabled={isUpdatingStatus}
                      onClick={() => void handleToggleModeratorStatus()}
                      data-testid="toggle-moderator-status-btn"
                      className={`inline-flex min-h-[36px] items-center gap-1.5 rounded-lg px-3 py-1.5 text-xs font-semibold text-white disabled:opacity-60 ${
                        detail.status === 'ACTIVE'
                          ? 'bg-[#D32F2F] hover:bg-[#B71C1C]'
                          : 'bg-emerald-600 hover:bg-emerald-700'
                      }`}
                    >
                      {detail.status === 'ACTIVE' ? (
                        <>
                          <UserX className="h-3.5 w-3.5" />
                          Deactivate
                        </>
                      ) : (
                        <>
                          <UserCheck className="h-3.5 w-3.5" />
                          Activate
                        </>
                      )}
                    </button>
                  </div>
                  {detail.permissions.length > 0 && (
                    <button
                      type="button"
                      onClick={() => void handleRevokeAll()}
                      data-testid="revoke-all-permissions-btn"
                      className="inline-flex items-center gap-1 text-xs font-semibold text-[#D32F2F] hover:underline"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                      Revoke All Module Permissions Immediately
                    </button>
                  )}
                </div>
              </div>

              {/* Assign Additional READ-ONLY Modules */}
              {unassignedGrantableModules.length > 0 && (
                <div className="rounded-xl border border-[#E4E4E7] bg-[#F8F9FA] p-4 space-y-3">
                  <div className="flex items-center justify-between">
                    <h4 className="text-xs font-bold uppercase tracking-wider text-[#18181B]">
                      Assign New Modules (Default READ-ONLY)
                    </h4>
                    <span className="text-[11px] text-[#52525B]">
                      Write / Create / Edit / Modify / Delete start OFF
                    </span>
                  </div>
                  <div className="flex flex-wrap gap-2">
                    {unassignedGrantableModules.map((mod) => {
                      const checked = selectedAssignModules.includes(mod.moduleKey);
                      return (
                        <label
                          key={mod.moduleKey}
                          className={`inline-flex cursor-pointer items-center gap-2 rounded-lg border px-3 py-1.5 text-xs font-semibold transition ${
                            checked
                              ? 'border-[#D32F2F] bg-[#FFEBEE] text-[#B71C1C]'
                              : 'border-[#E4E4E7] bg-white text-[#3F3F46]'
                          }`}
                        >
                          <input
                            type="checkbox"
                            checked={checked}
                            onChange={(e) => {
                              setSelectedAssignModules((prev) =>
                                e.target.checked
                                  ? [...prev, mod.moduleKey]
                                  : prev.filter((k) => k !== mod.moduleKey)
                              );
                            }}
                            className="accent-[#D32F2F]"
                          />
                          {mod.displayName}
                        </label>
                      );
                    })}
                  </div>
                  <div className="flex flex-wrap items-center gap-2">
                    <input
                      type="text"
                      value={assignReason}
                      onChange={(e) => setAssignReason(e.target.value)}
                      placeholder="Assignment reason (optional)..."
                      className="flex-1 min-w-[200px] rounded-lg border border-[#E4E4E7] bg-white px-3 py-1.5 text-xs text-[#18181B] focus:border-[#D32F2F] focus:outline-none"
                    />
                    <button
                      type="button"
                      disabled={selectedAssignModules.length === 0 || isAssigning}
                      onClick={() => void handleAssignReadOnlyModules()}
                      data-testid="assign-readonly-modules-btn"
                      className="inline-flex min-h-[36px] items-center gap-1.5 rounded-lg bg-[#18181B] px-3.5 py-1.5 text-xs font-semibold text-white hover:bg-[#27272A] disabled:opacity-50"
                    >
                      <Plus className="h-3.5 w-3.5" />
                      Assign READ-ONLY
                    </button>
                  </div>
                </div>
              )}

              {/* Per-Module Independent Permission Matrix */}
              <div className="space-y-2.5">
                <h4 className="text-xs font-bold uppercase tracking-wider text-[#52525B]">
                  Active Module Permission Matrix
                </h4>
                <div className="overflow-x-auto rounded-xl border border-[#E4E4E7]">
                  <table className="w-full min-w-[680px] border-collapse text-left text-xs">
                    <thead>
                      <tr className="border-b border-[#E4E4E7] bg-[#F8F9FA] text-[10px] font-bold uppercase tracking-wider text-[#52525B]">
                        <th className="px-3 py-2.5">Module</th>
                        <th className="px-2 py-2.5 text-center">Read</th>
                        <th className="px-2 py-2.5 text-center">Write</th>
                        <th className="px-2 py-2.5 text-center">Create</th>
                        <th className="px-2 py-2.5 text-center">Edit</th>
                        <th className="px-2 py-2.5 text-center">Modify</th>
                        <th className="px-2 py-2.5 text-center">Delete</th>
                        <th className="px-3 py-2.5">Expiry</th>
                        <th className="px-3 py-2.5 text-right">Actions</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-[#E4E4E7]">
                      {grantableModules.map((mod) => {
                        const perm = permissionByModule.get(mod.moduleKey.toUpperCase());
                        return (
                          <tr key={mod.moduleKey} data-testid={`perm-row-${mod.moduleKey}`}>
                            <td className="px-3 py-2.5">
                              <p className="font-bold text-[#18181B]">{mod.displayName}</p>
                              <p className="font-mono text-[10px] text-[#71717A]">{mod.moduleKey}</p>
                            </td>
                            {(['canRead', 'canWrite', 'canCreate', 'canEdit', 'canModify', 'canDelete'] as const).map(
                              (flag) => {
                                const val = perm ? perm[flag] : false;
                                return (
                                  <td key={flag} className="px-2 py-2.5 text-center">
                                    <span
                                      className={`inline-block rounded-full px-2 py-0.5 text-[10px] font-bold ${
                                        val
                                          ? 'bg-emerald-50 text-emerald-700'
                                          : 'bg-zinc-100 text-zinc-400'
                                      }`}
                                    >
                                      {val ? 'ON' : 'OFF'}
                                    </span>
                                  </td>
                                );
                              }
                            )}
                            <td className="px-3 py-2.5 text-[11px] text-[#52525B]">
                              {perm ? (
                                perm.expiresAt ? (
                                  <span className="inline-flex items-center gap-1 text-amber-800">
                                    <Clock className="h-3 w-3" />
                                    {formatDateTime(perm.expiresAt)}
                                  </span>
                                ) : (
                                  'Permanent'
                                )
                              ) : (
                                <span className="italic text-[#A1A1AA]">Unassigned</span>
                              )}
                            </td>
                            <td className="px-3 py-2.5 text-right">
                              <div className="flex justify-end gap-1.5">
                                <button
                                  type="button"
                                  onClick={() => openEditModuleModal(mod, perm)}
                                  data-testid={`edit-perm-${mod.moduleKey}`}
                                  className="rounded-lg border border-[#E4E4E7] bg-white px-2.5 py-1 text-[11px] font-semibold text-[#18181B] hover:border-[#D32F2F] hover:text-[#D32F2F]"
                                >
                                  {perm ? 'Configure' : 'Grant'}
                                </button>
                                {perm && (
                                  <button
                                    type="button"
                                    onClick={() => void handleRevokeModule(mod.moduleKey)}
                                    data-testid={`revoke-perm-${mod.moduleKey}`}
                                    className="rounded-lg border border-red-200 bg-[#FFEBEE] px-2.5 py-1 text-[11px] font-semibold text-[#B71C1C] hover:bg-red-100"
                                  >
                                    Revoke
                                  </button>
                                )}
                              </div>
                            </td>
                          </tr>
                        );
                      })}
                    </tbody>
                  </table>
                </div>
              </div>

              {/* Permanently Locked ADMIN-Only Modules */}
              {adminOnlyModules.length > 0 && (
                <div className="rounded-xl border border-zinc-200 bg-zinc-50 p-3.5 text-xs text-zinc-700">
                  <div className="flex items-center gap-1.5 font-bold text-zinc-900">
                    <ShieldAlert className="h-4 w-4 text-[#D32F2F]" />
                    Non-Delegable ADMIN-Only Modules (Always Denied for Moderators)
                  </div>
                  <div className="mt-2 flex flex-wrap gap-2">
                    {adminOnlyModules.map((m) => (
                      <span
                        key={m.moduleKey}
                        className="inline-flex items-center gap-1 rounded-full border border-zinc-300 bg-white px-2.5 py-0.5 text-[11px] font-semibold text-zinc-700"
                      >
                        <Lock className="h-3 w-3 text-[#D32F2F]" />
                        {m.displayName}
                      </span>
                    ))}
                  </div>
                </div>
              )}

              {/* Append-Only Permission Audit History */}
              <div className="space-y-2 border-t border-[#E4E4E7] pt-4">
                <div className="flex items-center gap-2">
                  <History className="h-4 w-4 text-[#52525B]" />
                  <h4 className="text-xs font-bold uppercase tracking-wider text-[#52525B]">
                    Append-Only Permission Audit Trail ({detail.recentAuditLogs.length})
                  </h4>
                </div>
                {detail.recentAuditLogs.length === 0 ? (
                  <p className="text-xs text-[#71717A]">No audit entries recorded yet.</p>
                ) : (
                  <ul className="space-y-2 max-h-64 overflow-y-auto" data-testid="moderator-audit-logs">
                    {detail.recentAuditLogs.map((log) => (
                      <li
                        key={log.id}
                        className="rounded-lg border border-[#E4E4E7] bg-[#FAFAFA] px-3 py-2 text-xs"
                      >
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <span className="font-bold text-[#18181B]">
                            {log.actionType.replace(/_/g, ' ')}
                            {log.moduleKey ? ` · ${log.moduleKey}` : ''}
                          </span>
                          <span className="text-[11px] text-[#71717A]">
                            {log.actorRole} ({log.actorEmail ?? 'system'}) · {formatDateTime(log.createdAt)}
                          </span>
                        </div>
                        {log.reason && <p className="mt-0.5 text-[#52525B]">{log.reason}</p>}
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            </div>
          )}
        </section>
      </div>

      {/* Create Moderator Modal */}
      {showCreateModal && (
        <div
          role="dialog"
          aria-modal="true"
          aria-label="Create Moderator Account"
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4"
        >
          <form
            onSubmit={(e) => void handleCreateModerator(e)}
            className="max-h-[90vh] w-full max-w-lg overflow-y-auto rounded-2xl border border-[#E4E4E7] bg-white p-6 shadow-xl space-y-4"
          >
            <div className="flex items-start justify-between">
              <div>
                <h3 className="text-lg font-bold text-[#18181B]">Create Moderator Account</h3>
                <p className="text-xs text-[#52525B]">
                  Moderators start with READ-ONLY access on selected modules. All write/approval flags remain OFF.
                </p>
              </div>
              <button
                type="button"
                aria-label="Close create moderator modal"
                onClick={() => setShowCreateModal(false)}
                className="rounded-lg p-1 text-[#71717A] hover:bg-[#F4F4F5]"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
              <label className="text-xs font-semibold text-[#18181B]">
                Full Name
                <input
                  type="text"
                  required
                  value={newFullName}
                  onChange={(e) => setNewFullName(e.target.value)}
                  data-testid="create-mod-name"
                  className="mt-1 w-full rounded-lg border border-[#E4E4E7] px-3 py-2 text-sm"
                />
              </label>
              <label className="text-xs font-semibold text-[#18181B]">
                Email
                <input
                  type="email"
                  required
                  value={newEmail}
                  onChange={(e) => setNewEmail(e.target.value)}
                  data-testid="create-mod-email"
                  className="mt-1 w-full rounded-lg border border-[#E4E4E7] px-3 py-2 text-sm"
                />
              </label>
              <label className="text-xs font-semibold text-[#18181B]">
                Phone
                <input
                  type="text"
                  required
                  value={newPhone}
                  onChange={(e) => setNewPhone(e.target.value)}
                  data-testid="create-mod-phone"
                  className="mt-1 w-full rounded-lg border border-[#E4E4E7] px-3 py-2 text-sm"
                />
              </label>
              <label className="text-xs font-semibold text-[#18181B]">
                City
                <input
                  type="text"
                  value={newCity}
                  onChange={(e) => setNewCity(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-[#E4E4E7] px-3 py-2 text-sm"
                />
              </label>
            </div>

            <label className="block text-xs font-semibold text-[#18181B]">
              Initial Password (min 10 characters; moderator must change on first login)
              <input
                type="password"
                required
                minLength={10}
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
                data-testid="create-mod-password"
                className="mt-1 w-full rounded-lg border border-[#E4E4E7] px-3 py-2 text-sm"
              />
            </label>

            <div>
              <p className="text-xs font-semibold text-[#18181B]">
                Initial Authorized Modules (READ-ONLY)
              </p>
              <div className="mt-1.5 flex flex-wrap gap-2">
                {grantableModules.map((mod) => {
                  const checked = newInitialModules.includes(mod.moduleKey);
                  return (
                    <label
                      key={mod.moduleKey}
                      className={`inline-flex cursor-pointer items-center gap-1.5 rounded-lg border px-2.5 py-1.5 text-xs font-semibold ${
                        checked
                          ? 'border-[#D32F2F] bg-[#FFEBEE] text-[#B71C1C]'
                          : 'border-[#E4E4E7] bg-white text-[#3F3F46]'
                      }`}
                    >
                      <input
                        type="checkbox"
                        checked={checked}
                        onChange={(e) =>
                          setNewInitialModules((prev) =>
                            e.target.checked
                              ? [...prev, mod.moduleKey]
                              : prev.filter((k) => k !== mod.moduleKey)
                          )
                        }
                        className="accent-[#D32F2F]"
                      />
                      {mod.displayName}
                    </label>
                  );
                })}
              </div>
            </div>

            <label className="block text-xs font-semibold text-[#18181B]">
              Provisioning Audit Note
              <input
                type="text"
                value={newCreateReason}
                onChange={(e) => setNewCreateReason(e.target.value)}
                placeholder="e.g., Assigned to inspect live verification photos."
                className="mt-1 w-full rounded-lg border border-[#E4E4E7] px-3 py-2 text-sm"
              />
            </label>

            {createError && (
              <p role="alert" className="text-xs font-semibold text-[#D32F2F]">
                {createError}
              </p>
            )}

            <div className="flex justify-end gap-2 pt-2">
              <button
                type="button"
                disabled={isCreating}
                onClick={() => setShowCreateModal(false)}
                className="rounded-lg border border-[#E4E4E7] px-4 py-2 text-xs font-semibold text-[#3F3F46]"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={isCreating}
                data-testid="submit-create-moderator-btn"
                className="rounded-lg bg-[#D32F2F] px-4 py-2 text-xs font-semibold text-white hover:bg-[#B71C1C] disabled:opacity-60"
              >
                {isCreating ? 'Creating...' : 'Create Moderator'}
              </button>
            </div>
          </form>
        </div>
      )}

      {/* Granular Module Permission Configuration Modal */}
      {editingModule && detail && (
        <div
          role="dialog"
          aria-modal="true"
          aria-label={`Configure ${editingModule.displayName} Permissions`}
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4"
        >
          <div className="max-h-[90vh] w-full max-w-md overflow-y-auto rounded-2xl border border-[#E4E4E7] bg-white p-6 shadow-xl space-y-4">
            <div className="flex items-start justify-between">
              <div>
                <h3 className="text-base font-bold text-[#18181B]">
                  Configure {editingModule.displayName}
                </h3>
                <p className="text-xs text-[#52525B]">
                  Moderator: {detail.fullName} ({detail.email})
                </p>
              </div>
              <button
                type="button"
                aria-label="Close permission modal"
                onClick={() => setEditingModule(null)}
                className="rounded-lg p-1 text-[#71717A] hover:bg-[#F4F4F5]"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <div className="rounded-xl border border-blue-200 bg-blue-50/70 p-3 text-[11px] text-blue-900">
              Each operation flag is strictly independent. Enabling <strong>Write</strong> does not automatically enable Create, Edit, Modify, or Delete. Approve/Reject remains exclusively ADMIN-only.
            </div>

            <div className="grid grid-cols-2 gap-2.5">
              {(
                [
                  ['canRead', 'Read', editingModule.supportsRead],
                  ['canWrite', 'Write', editingModule.supportsWrite],
                  ['canCreate', 'Create', editingModule.supportsCreate],
                  ['canEdit', 'Edit', editingModule.supportsEdit],
                  ['canModify', 'Modify', editingModule.supportsModify],
                  ['canDelete', 'Delete', editingModule.supportsDelete],
                ] as const
              ).map(([field, label, supported]) => (
                <label
                  key={field}
                  className={`flex items-center gap-2 rounded-lg border p-2.5 text-xs font-semibold ${
                    supported
                      ? 'cursor-pointer border-[#E4E4E7] bg-white text-[#18181B]'
                      : 'cursor-not-allowed border-zinc-200 bg-zinc-50 text-zinc-400'
                  }`}
                >
                  <input
                    type="checkbox"
                    disabled={!supported}
                    checked={draft[field]}
                    onChange={(e) =>
                      setDraft((prev) => ({ ...prev, [field]: e.target.checked }))
                    }
                    data-testid={`perm-flag-${field}`}
                    className="h-4 w-4 accent-[#D32F2F]"
                  />
                  <span>{label}</span>
                  {!supported && <span className="ml-auto text-[10px]">N/A</span>}
                </label>
              ))}
            </div>

            <div className="space-y-2">
              <p className="text-xs font-semibold text-[#18181B]">Grant Duration</p>
              <div className="flex items-center gap-3 text-xs">
                <label className="inline-flex items-center gap-1.5 font-medium">
                  <input
                    type="radio"
                    name="durationMode"
                    checked={draft.durationMode === 'PERMANENT'}
                    onChange={() => setDraft((prev) => ({ ...prev, durationMode: 'PERMANENT' }))}
                    className="accent-[#D32F2F]"
                  />
                  Permanent (until revoked)
                </label>
                <label className="inline-flex items-center gap-1.5 font-medium">
                  <input
                    type="radio"
                    name="durationMode"
                    checked={draft.durationMode === 'TEMPORARY'}
                    onChange={() => setDraft((prev) => ({ ...prev, durationMode: 'TEMPORARY' }))}
                    className="accent-[#D32F2F]"
                  />
                  Temporary (auto-expires)
                </label>
              </div>
              {draft.durationMode === 'TEMPORARY' && (
                <label className="block text-xs font-semibold text-[#18181B]">
                  Duration in Hours (1–720)
                  <input
                    type="number"
                    min={1}
                    max={720}
                    value={draft.durationHours}
                    onChange={(e) =>
                      setDraft((prev) => ({ ...prev, durationHours: e.target.value }))
                    }
                    data-testid="perm-duration-hours"
                    className="mt-1 w-full rounded-lg border border-[#E4E4E7] px-3 py-1.5 text-sm"
                  />
                </label>
              )}
            </div>

            <label className="block text-xs font-semibold text-[#18181B]">
              Mandatory Audit Reason
              <textarea
                rows={2}
                value={draft.reason}
                onChange={(e) => setDraft((prev) => ({ ...prev, reason: e.target.value }))}
                data-testid="perm-audit-reason"
                placeholder="Document why these module permissions are granted or changed..."
                className="mt-1 w-full rounded-lg border border-[#E4E4E7] px-3 py-2 text-sm"
              />
            </label>

            {permModalError && (
              <p role="alert" className="text-xs font-semibold text-[#D32F2F]">
                {permModalError}
              </p>
            )}

            <div className="flex justify-end gap-2">
              <button
                type="button"
                disabled={isSavingPerm}
                onClick={() => setEditingModule(null)}
                className="rounded-lg border border-[#E4E4E7] px-4 py-2 text-xs font-semibold text-[#3F3F46]"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={isSavingPerm}
                onClick={() => void handleSaveModulePermission()}
                data-testid="save-module-permission-btn"
                className="inline-flex items-center gap-1.5 rounded-lg bg-[#D32F2F] px-4 py-2 text-xs font-semibold text-white hover:bg-[#B71C1C] disabled:opacity-60"
              >
                <ShieldCheck className="h-3.5 w-3.5" />
                {isSavingPerm ? 'Saving...' : 'Save Permissions'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
