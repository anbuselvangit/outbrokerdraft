import type {
  AdminLoginPayload,
  AdminProfile,
  AdminSessionResponse,
  HealthPayload,
  InitialAdminSetupPayload,
  SetupStatusResponse,
} from '../types/admin';
import { apiRequest } from './apiClient';

export const adminAuthApi = {
  async checkHealth(): Promise<HealthPayload> {
    const envelope = await apiRequest<HealthPayload>('/health', {
      method: 'GET',
      skipAuthHandling: true,
    });
    if (!envelope.data) {
      throw new Error('Health check returned no payload.');
    }
    return envelope.data;
  },

  async getSetupStatus(): Promise<SetupStatusResponse> {
    const envelope = await apiRequest<SetupStatusResponse>('/admin/auth/setup-status', {
      method: 'GET',
      skipAuthHandling: true,
    });
    if (!envelope.data) {
      throw new Error('Setup status payload missing.');
    }
    return envelope.data;
  },

  async claimInitialAdmin(payload: InitialAdminSetupPayload): Promise<AdminSessionResponse> {
    const { setupSecret, ...body } = payload;
    const envelope = await apiRequest<AdminSessionResponse>('/admin/auth/setup', {
      method: 'POST',
      body,
      headers: setupSecret ? { 'X-Admin-Setup-Secret': setupSecret } : undefined,
      skipAuthHandling: true,
    });
    if (!envelope.data) {
      throw new Error('Admin setup did not return a session.');
    }
    return envelope.data;
  },

  async login(payload: AdminLoginPayload): Promise<AdminSessionResponse> {
    const envelope = await apiRequest<AdminSessionResponse>('/admin/auth/login', {
      method: 'POST',
      body: payload,
      skipAuthHandling: true,
    });
    if (!envelope.data) {
      throw new Error('Admin login did not return a session.');
    }
    return envelope.data;
  },

  async refresh(refreshToken: string): Promise<AdminSessionResponse> {
    const envelope = await apiRequest<AdminSessionResponse>('/admin/auth/refresh', {
      method: 'POST',
      body: { refreshToken },
      skipAuthHandling: true,
    });
    if (!envelope.data) {
      throw new Error('Token refresh did not return a session.');
    }
    return envelope.data;
  },

  async getProfile(accessToken: string): Promise<AdminProfile> {
    const envelope = await apiRequest<AdminProfile>('/admin/auth/me', {
      method: 'GET',
      accessToken,
    });
    if (!envelope.data) {
      throw new Error('Admin profile missing.');
    }
    return envelope.data;
  },

  async changePassword(
    accessToken: string,
    payload: { currentPassword: string; newPassword: string }
  ): Promise<AdminSessionResponse> {
    const envelope = await apiRequest<AdminSessionResponse>('/admin/auth/change-password', {
      method: 'POST',
      accessToken,
      body: payload,
    });
    if (!envelope.data) {
      throw new Error('Password change did not return a refreshed session.');
    }
    return envelope.data;
  },

  async logout(accessToken: string, refreshToken?: string | null): Promise<void> {
    await apiRequest<null>('/admin/auth/logout', {
      method: 'POST',
      accessToken,
      body: { refreshToken: refreshToken ?? null },
      skipAuthHandling: true,
    });
  },
};
