import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { adminAuthApi } from '../services/adminAuthApi';
import { ApiClientError } from '../services/apiClient';
import type {
  AdminLoginPayload,
  AdminProfile,
  AdminSessionResponse,
  HealthPayload,
  InitialAdminSetupPayload,
  SetupStatusResponse,
} from '../types/admin';

interface AdminAuthContextValue {
  admin: AdminProfile | null;
  accessToken: string | null;
  isAuthenticated: boolean;
  isBootstrapping: boolean;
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

function assertAdminSession(session: AdminSessionResponse): void {
  if (!session.accessToken || session.admin.role.toUpperCase() !== 'ADMIN') {
    throw new ApiClientError(
      'Access denied: Server response does not carry an active ADMIN session.',
      403
    );
  }
}

/**
 * Holds Admin Bearer tokens strictly in React memory (never persisted to localStorage or sessionStorage).
 */
export function AdminAuthProvider({ children }: { children: React.ReactNode }) {
  const [admin, setAdmin] = useState<AdminProfile | null>(null);
  const [accessToken, setAccessToken] = useState<string | null>(null);
  const [refreshToken, setRefreshToken] = useState<string | null>(null);
  const [setupStatus, setSetupStatus] = useState<SetupStatusResponse | null>(null);
  const [backendHealth, setBackendHealth] = useState<HealthPayload | null>(null);
  const [backendError, setBackendError] = useState<string | null>(null);
  const [isBootstrapping, setIsBootstrapping] = useState(true);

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

  const clearSession = useCallback(() => {
    setAdmin(null);
    setAccessToken(null);
    setRefreshToken(null);
  }, []);

  const applySession = useCallback((session: AdminSessionResponse) => {
    assertAdminSession(session);
    setAdmin(session.admin);
    setAccessToken(session.accessToken);
    setRefreshToken(session.refreshToken);
    setSetupStatus({
      setupRequired: false,
      envManaged: setupStatus?.envManaged ?? false,
      message: 'Administrator portal active.',
    });
  }, [setupStatus?.envManaged]);

  const login = useCallback(
    async (payload: AdminLoginPayload) => {
      const session = await adminAuthApi.login(payload);
      applySession(session);
    },
    [applySession]
  );

  const claimInitialAdmin = useCallback(
    async (payload: InitialAdminSetupPayload) => {
      const session = await adminAuthApi.claimInitialAdmin(payload);
      applySession(session);
    },
    [applySession]
  );

  const changePassword = useCallback(
    async (currentPassword: string, newPassword: string) => {
      if (!accessToken) {
        throw new ApiClientError('No active administrator session.', 401);
      }
      const rotated = await adminAuthApi.changePassword(accessToken, {
        currentPassword,
        newPassword,
      });
      applySession(rotated);
    },
    [accessToken, applySession]
  );

  const refreshProfile = useCallback(async (): Promise<AdminProfile> => {
    if (!accessToken) {
      throw new ApiClientError('No active administrator session.', 401);
    }
    try {
      const profile = await adminAuthApi.getProfile(accessToken);
      if (profile.role.toUpperCase() !== 'ADMIN') {
        clearSession();
        throw new ApiClientError('Administrator privileges are no longer valid.', 403);
      }
      setAdmin(profile);
      return profile;
    } catch (err) {
      if (err instanceof ApiClientError && err.status === 401 && refreshToken) {
        try {
          const rotated = await adminAuthApi.refresh(refreshToken);
          applySession(rotated);
          return rotated.admin;
        } catch {
          clearSession();
          throw new ApiClientError('Your session expired. Please sign in again.', 401);
        }
      }
      if (err instanceof ApiClientError && (err.status === 401 || err.status === 403)) {
        clearSession();
      }
      throw err;
    }
  }, [accessToken, refreshToken, applySession, clearSession]);

  const logout = useCallback(async () => {
    const tokenToRevoke = accessToken;
    const refreshToRevoke = refreshToken;
    clearSession();
    if (tokenToRevoke) {
      try {
        await adminAuthApi.logout(tokenToRevoke, refreshToRevoke);
      } catch {
        // Local in-memory session is already cleared even if backend is temporarily unreachable
      }
    }
  }, [accessToken, refreshToken, clearSession]);

  const value = useMemo<AdminAuthContextValue>(
    () => ({
      admin,
      accessToken,
      isAuthenticated: Boolean(admin && accessToken && admin.role.toUpperCase() === 'ADMIN'),
      isBootstrapping,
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
      isBootstrapping,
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
