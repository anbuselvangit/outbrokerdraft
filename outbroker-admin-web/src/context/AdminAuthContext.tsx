import React, {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react';
import { adminAuthApi } from '../services/adminAuthApi';
import { adminModeratorApi } from '../services/adminModeratorApi';
import { ApiClientError, configureApiAuthHandlers } from '../services/apiClient';
import type {
  AdminLoginPayload,
  AdminProfile,
  AdminSessionResponse,
  EffectiveModulePermission,
  HealthPayload,
  InitialAdminSetupPayload,
  PermissionModuleKey,
  PermissionOperation,
  SetupStatusResponse,
} from '../types/admin';
import { computeProactiveRefreshDelayMs } from '../utils/jwtExpiry';

interface AdminAuthContextValue {
  admin: AdminProfile | null;
  accessToken: string | null;
  isAuthenticated: boolean;
  isAdmin: boolean;
  isModerator: boolean;
  effectivePermissions: EffectiveModulePermission[];
  hasPermission: (moduleKey: PermissionModuleKey | string, operation: PermissionOperation) => boolean;
  refreshPermissions: () => Promise<EffectiveModulePermission[]>;
  isBootstrapping: boolean;
  /** Monotonically incremented whenever a session ends so authenticated React trees unmount cleanly. */
  sessionKey: number;
  sessionNotice: string | null;
  clearSessionNotice: () => void;
  setupStatus: SetupStatusResponse | null;
  backendHealth: HealthPayload | null;
  backendError: string | null;
  login: (payload: AdminLoginPayload) => Promise<void>;
  claimInitialAdmin: (payload: InitialAdminSetupPayload) => Promise<void>;
  changePassword: (currentPassword: string, newPassword: string) => Promise<void>;
  refreshProfile: () => Promise<AdminProfile>;
  logout: () => Promise<void>;
  recheckBackend: () => Promise<void>;
}

const AdminAuthContext = createContext<AdminAuthContextValue | null>(null);

function isPortalRole(role?: string | null): boolean {
  const normalized = (role ?? '').toUpperCase();
  return normalized === 'ADMIN' || normalized === 'MODERATOR';
}

function assertPortalSession(session: AdminSessionResponse): void {
  if (!session.accessToken || !isPortalRole(session.admin?.role)) {
    throw new ApiClientError(
      'Access denied: Server response does not carry an active ADMIN or MODERATOR session.',
      403
    );
  }
}

function isPermissionRowActive(perm: EffectiveModulePermission): boolean {
  if (!perm.expiresAt) return true;
  const expiryMs = Date.parse(perm.expiresAt);
  return Number.isNaN(expiryMs) ? true : expiryMs > Date.now();
}

function matchOperation(perm: EffectiveModulePermission, operation: PermissionOperation): boolean {
  switch (operation) {
    case 'READ':
      return perm.canRead;
    case 'WRITE':
      return perm.canWrite;
    case 'CREATE':
      return perm.canCreate;
    case 'EDIT':
      return perm.canEdit;
    case 'MODIFY':
      return perm.canModify;
    case 'DELETE':
      return perm.canDelete;
    default:
      return false;
  }
}

/**
 * Holds Admin/Moderator Bearer & refresh tokens strictly in React memory (never persisted to
 * localStorage, sessionStorage, IndexedDB, or Cache Storage).
 *
 * Security guarantees:
 *  - Role & effective permissions always come from live backend responses (never hardcoded).
 *  - Proactive refresh scheduled 60s before JWT `exp`.
 *  - Single-flight reactive refresh on HTTP 401 with at most one retry.
 *  - Immediate in-memory wipe on logout, unrecoverable 401, or ADMIN-level 403.
 *  - On MODERATOR HTTP 403 (e.g. dynamically revoked or expired module permission),
 *    immediately re-syncs live effective permissions from PostgreSQL; wipes session if account is inactive.
 */
export function AdminAuthProvider({ children }: { children: React.ReactNode }) {
  const [admin, setAdmin] = useState<AdminProfile | null>(null);
  const [accessToken, setAccessToken] = useState<string | null>(null);
  const [refreshToken, setRefreshToken] = useState<string | null>(null);
  const [effectivePermissions, setEffectivePermissions] = useState<EffectiveModulePermission[]>([]);
  const [sessionKey, setSessionKey] = useState(0);
  const [sessionNotice, setSessionNotice] = useState<string | null>(null);
  const [setupStatus, setSetupStatus] = useState<SetupStatusResponse | null>(null);
  const [backendHealth, setBackendHealth] = useState<HealthPayload | null>(null);
  const [backendError, setBackendError] = useState<string | null>(null);
  const [isBootstrapping, setIsBootstrapping] = useState(true);

  const accessTokenRef = useRef<string | null>(null);
  const refreshTokenRef = useRef<string | null>(null);
  const roleRef = useRef<string | null>(null);
  const sessionEpochRef = useRef<number>(0);
  const refreshInFlightRef = useRef<Promise<string | null> | null>(null);
  const refreshTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const lastProactiveTokenRef = useRef<string | null>(null);

  const clearRefreshTimer = useCallback(() => {
    if (refreshTimerRef.current !== null) {
      clearTimeout(refreshTimerRef.current);
      refreshTimerRef.current = null;
    }
  }, []);

  const clearSessionNotice = useCallback(() => {
    setSessionNotice(null);
  }, []);

  const recheckBackend = useCallback(async () => {
    setBackendError(null);
    try {
      const [health, status] = await Promise.all([
        adminAuthApi.checkHealth(),
        adminAuthApi.getSetupStatus(),
      ]);
      setBackendHealth(health);
      setSetupStatus(status);
    } catch (err) {
      const message =
        err instanceof Error ? err.message : 'Unable to connect to the OUTBROKER backend.';
      setBackendError(message);
      setBackendHealth(null);
    } finally {
      setIsBootstrapping(false);
    }
  }, []);

  useEffect(() => {
    void recheckBackend();
  }, [recheckBackend]);

  const clearSession = useCallback(
    (notice?: string | null) => {
      sessionEpochRef.current += 1;
      clearRefreshTimer();
      refreshInFlightRef.current = null;
      lastProactiveTokenRef.current = null;
      accessTokenRef.current = null;
      refreshTokenRef.current = null;
      roleRef.current = null;
      setAdmin(null);
      setAccessToken(null);
      setRefreshToken(null);
      setEffectivePermissions([]);
      setSessionKey((prev) => prev + 1);
      if (notice !== undefined) {
        setSessionNotice(notice);
      }
    },
    [clearRefreshTimer]
  );

  const applySession = useCallback((session: AdminSessionResponse) => {
    assertPortalSession(session);
    accessTokenRef.current = session.accessToken;
    refreshTokenRef.current = session.refreshToken;
    roleRef.current = session.admin.role.toUpperCase();
    setAdmin(session.admin);
    setAccessToken(session.accessToken);
    setRefreshToken(session.refreshToken);
    setEffectivePermissions(session.admin.effectivePermissions ?? []);
    setSessionNotice(null);
    setSetupStatus((prev) => ({
      setupRequired: false,
      envManaged: prev?.envManaged ?? false,
      message: 'Administrator portal active.',
    }));
  }, []);

  const refreshProfile = useCallback(async (): Promise<AdminProfile> => {
    const token = accessTokenRef.current;
    if (!token) {
      throw new ApiClientError('No active administrator session.', 401);
    }
    const profile = await adminAuthApi.getProfile(token);
    if (!isPortalRole(profile.role)) {
      clearSession('Portal privileges are no longer valid.');
      throw new ApiClientError('Portal privileges are no longer valid.', 403);
    }
    roleRef.current = profile.role.toUpperCase();
    setAdmin(profile);
    if (profile.effectivePermissions) {
      setEffectivePermissions(profile.effectivePermissions);
    }
    return profile;
  }, [clearSession]);

  const refreshPermissions = useCallback(async (): Promise<EffectiveModulePermission[]> => {
    const token = accessTokenRef.current;
    if (!token) {
      return [];
    }
    const res = await adminModeratorApi.getMyPermissions(token);
    setEffectivePermissions(res.permissions ?? []);
    setAdmin((prev) =>
      prev
        ? {
            ...prev,
            permissionVersion: res.permissionVersion,
            effectivePermissions: res.permissions ?? [],
          }
        : prev
    );
    return res.permissions ?? [];
  }, []);

  const tryRefreshSession = useCallback(async (): Promise<string | null> => {
    const activeRefreshToken = refreshTokenRef.current;
    if (!activeRefreshToken) {
      return null;
    }

    if (refreshInFlightRef.current) {
      return refreshInFlightRef.current;
    }

    const requestEpoch = sessionEpochRef.current;

    let refreshPromise: Promise<string | null> | null = null;
    refreshPromise = (async (): Promise<string | null> => {
      try {
        const rotated = await adminAuthApi.refresh(activeRefreshToken);
        if (sessionEpochRef.current !== requestEpoch) {
          return null;
        }
        applySession(rotated);
        return rotated.accessToken;
      } catch {
        if (sessionEpochRef.current === requestEpoch) {
          clearSession(
            'Your session expired or was revoked. All sensitive data has been cleared. Please sign in again.'
          );
        }
        return null;
      } finally {
        if (refreshInFlightRef.current === refreshPromise) {
          refreshInFlightRef.current = null;
        }
      }
    })();

    refreshInFlightRef.current = refreshPromise;
    return refreshPromise;
  }, [applySession, clearSession]);

  // Register global 401 single-flight refresh & 401/403 failure hooks with apiClient.
  useEffect(() => {
    configureApiAuthHandlers({
      onTryRefresh: tryRefreshSession,
      onAuthFailure: (status, message) => {
        if (!accessTokenRef.current) {
          return;
        }
        if (status === 403 && roleRef.current === 'MODERATOR') {
          // For moderators, a 403 usually indicates a module permission was revoked or expired.
          // Sync live permissions immediately; only clear session if the account itself is deactivated.
          setSessionNotice(
            message ||
              'Permission denied (HTTP 403). Your active module permissions have been refreshed from the server.'
          );
          void refreshPermissions().catch(() => {
            clearSession(
              'Your moderator session is no longer active. Please contact the Administrator.'
            );
          });
          return;
        }
        const notice =
          status === 403
            ? message ||
              'Access denied (HTTP 403). Authorization failed and in-memory data has been cleared.'
            : message ||
              'Your session expired (HTTP 401). Please sign in again.';
        clearSession(notice);
      },
    });
    return () => {
      configureApiAuthHandlers(null);
    };
  }, [tryRefreshSession, clearSession, refreshPermissions]);

  // Proactive JWT `exp` expiry scheduler (refreshes 60 seconds prior to access token expiration).
  useEffect(() => {
    clearRefreshTimer();
    if (!accessToken || !refreshToken) {
      return;
    }
    if (lastProactiveTokenRef.current === accessToken) {
      return;
    }

    const delayMs = computeProactiveRefreshDelayMs(accessToken);
    if (delayMs === null) {
      return;
    }

    const scheduledEpoch = sessionEpochRef.current;
    const scheduledToken = accessToken;

    refreshTimerRef.current = setTimeout(() => {
      if (sessionEpochRef.current !== scheduledEpoch || accessTokenRef.current !== scheduledToken) {
        return;
      }
      lastProactiveTokenRef.current = scheduledToken;
      void tryRefreshSession();
    }, delayMs);

    return () => {
      clearRefreshTimer();
    };
  }, [accessToken, refreshToken, clearRefreshTimer, tryRefreshSession]);

  const login = useCallback(
    async (payload: AdminLoginPayload) => {
      const session = await adminAuthApi.login(payload);
      sessionEpochRef.current += 1;
      applySession(session);
    },
    [applySession]
  );

  const claimInitialAdmin = useCallback(
    async (payload: InitialAdminSetupPayload) => {
      const session = await adminAuthApi.claimInitialAdmin(payload);
      sessionEpochRef.current += 1;
      applySession(session);
    },
    [applySession]
  );

  const changePassword = useCallback(
    async (currentPassword: string, newPassword: string) => {
      const token = accessTokenRef.current;
      if (!token) {
        throw new ApiClientError('No active administrator session.', 401);
      }
      const rotated = await adminAuthApi.changePassword(token, {
        currentPassword,
        newPassword,
      });
      applySession(rotated);
    },
    [applySession]
  );

  const logout = useCallback(async () => {
    const tokenToRevoke = accessTokenRef.current;
    const refreshToRevoke = refreshTokenRef.current;
    clearSession('You have been signed out of OUTBROKER ADMIN.');
    if (tokenToRevoke) {
      try {
        await adminAuthApi.logout(tokenToRevoke, refreshToRevoke);
      } catch {
        // Local in-memory session is already cleared even if backend is temporarily unreachable.
      }
    }
  }, [clearSession]);

  const isAdmin = Boolean(admin && accessToken && admin.role.toUpperCase() === 'ADMIN');
  const isModerator = Boolean(admin && accessToken && admin.role.toUpperCase() === 'MODERATOR');

  const hasPermission = useCallback(
    (moduleKey: PermissionModuleKey | string, operation: PermissionOperation): boolean => {
      if (isAdmin) return true;
      if (!isModerator) return false;
      const target = moduleKey.toUpperCase();
      const row = effectivePermissions.find((p) => p.moduleKey.toUpperCase() === target);
      if (!row || !isPermissionRowActive(row)) return false;
      return matchOperation(row, operation);
    },
    [isAdmin, isModerator, effectivePermissions]
  );

  const value = useMemo<AdminAuthContextValue>(
    () => ({
      admin,
      accessToken,
      isAuthenticated: isAdmin || isModerator,
      isAdmin,
      isModerator,
      effectivePermissions,
      hasPermission,
      refreshPermissions,
      isBootstrapping,
      sessionKey,
      sessionNotice,
      clearSessionNotice,
      setupStatus,
      backendHealth,
      backendError,
      login,
      claimInitialAdmin,
      changePassword,
      refreshProfile,
      logout,
      recheckBackend,
    }),
    [
      admin,
      accessToken,
      isAdmin,
      isModerator,
      effectivePermissions,
      hasPermission,
      refreshPermissions,
      isBootstrapping,
      sessionKey,
      sessionNotice,
      clearSessionNotice,
      setupStatus,
      backendHealth,
      backendError,
      login,
      claimInitialAdmin,
      changePassword,
      refreshProfile,
      logout,
      recheckBackend,
    ]
  );

  return <AdminAuthContext.Provider value={value}>{children}</AdminAuthContext.Provider>;
}

export function useAdminAuth(): AdminAuthContextValue {
  const ctx = useContext(AdminAuthContext);
  if (!ctx) {
    throw new Error('useAdminAuth must be used inside AdminAuthProvider.');
  }
  return ctx;
}
