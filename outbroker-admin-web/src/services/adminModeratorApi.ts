import { apiRequest } from './apiClient';
import type {
  ApprovePermissionRequestPayload,
  CreateModeratorPayload,
  EffectiveModulePermission,
  ModeratorDetail,
  ModeratorSummary,
  MyEffectivePermissionsResponse,
  PermissionAuditEntry,
  PermissionModuleItem,
  PermissionRequestItem,
  SubmitPermissionRequestPayload,
  UpdateModeratorPermissionPayload,
} from '../types/admin';

export const adminModeratorApi = {
  // ---- ADMIN-only Moderator & Module Management ----

  async listPermissionModules(accessToken: string): Promise<PermissionModuleItem[]> {
    const res = await apiRequest<PermissionModuleItem[]>('/admin/moderators/modules', {
      method: 'GET',
      accessToken,
    });
    return res.data ?? [];
  },

  async listModerators(accessToken: string, search?: string): Promise<ModeratorSummary[]> {
    const query = search && search.trim().length > 0 ? `?search=${encodeURIComponent(search.trim())}` : '';
    const res = await apiRequest<ModeratorSummary[]>(`/admin/moderators${query}`, {
      method: 'GET',
      accessToken,
    });
    return res.data ?? [];
  },

  async createModerator(
    accessToken: string,
    payload: CreateModeratorPayload
  ): Promise<ModeratorDetail> {
    const res = await apiRequest<ModeratorDetail>('/admin/moderators', {
      method: 'POST',
      accessToken,
      body: payload,
    });
    if (!res.data) {
      throw new Error('Failed to create moderator account.');
    }
    return res.data;
  },

  async getModeratorDetail(accessToken: string, moderatorId: number): Promise<ModeratorDetail> {
    const res = await apiRequest<ModeratorDetail>(`/admin/moderators/${moderatorId}`, {
      method: 'GET',
      accessToken,
    });
    if (!res.data) {
      throw new Error('Moderator details not found.');
    }
    return res.data;
  },

  async updateModeratorStatus(
    accessToken: string,
    moderatorId: number,
    status: 'ACTIVE' | 'SUSPENDED',
    reason: string
  ): Promise<ModeratorDetail> {
    const res = await apiRequest<ModeratorDetail>(`/admin/moderators/${moderatorId}/status`, {
      method: 'PATCH',
      accessToken,
      body: { status, reason },
    });
    if (!res.data) {
      throw new Error('Failed to update moderator status.');
    }
    return res.data;
  },

  async assignReadOnlyModules(
    accessToken: string,
    moderatorId: number,
    moduleKeys: string[],
    reason?: string
  ): Promise<EffectiveModulePermission[]> {
    const res = await apiRequest<EffectiveModulePermission[]>(
      `/admin/moderators/${moderatorId}/permissions/assign-modules`,
      {
        method: 'POST',
        accessToken,
        body: { moduleKeys, reason },
      }
    );
    return res.data ?? [];
  },

  async updateModeratorModulePermission(
    accessToken: string,
    moderatorId: number,
    moduleKey: string,
    payload: UpdateModeratorPermissionPayload
  ): Promise<EffectiveModulePermission> {
    const res = await apiRequest<EffectiveModulePermission>(
      `/admin/moderators/${moderatorId}/permissions/${encodeURIComponent(moduleKey)}`,
      {
        method: 'PUT',
        accessToken,
        body: payload,
      }
    );
    if (!res.data) {
      throw new Error('Failed to update module permissions.');
    }
    return res.data;
  },

  async revokeModeratorModulePermission(
    accessToken: string,
    moderatorId: number,
    moduleKey: string,
    reason?: string
  ): Promise<void> {
    await apiRequest<unknown>(
      `/admin/moderators/${moderatorId}/permissions/${encodeURIComponent(moduleKey)}`,
      {
        method: 'DELETE',
        accessToken,
        body: { reason: reason || 'Revoked by administrator.' },
      }
    );
  },

  async revokeAllModeratorPermissions(
    accessToken: string,
    moderatorId: number,
    reason?: string
  ): Promise<void> {
    await apiRequest<unknown>(`/admin/moderators/${moderatorId}/permissions`, {
      method: 'DELETE',
      accessToken,
      body: { reason: reason || 'All permissions revoked by administrator.' },
    });
  },

  async getModeratorAuditLogs(
    accessToken: string,
    moderatorId: number
  ): Promise<PermissionAuditEntry[]> {
    const res = await apiRequest<PermissionAuditEntry[]>(
      `/admin/moderators/${moderatorId}/audit-logs`,
      {
        method: 'GET',
        accessToken,
      }
    );
    return res.data ?? [];
  },

  // ---- ADMIN-only Permission Request Review ----

  async listAllPermissionRequests(
    accessToken: string,
    status: string = 'ALL'
  ): Promise<PermissionRequestItem[]> {
    const query = status && status !== 'ALL' ? `?status=${encodeURIComponent(status)}` : '';
    const res = await apiRequest<PermissionRequestItem[]>(
      `/admin/permission-requests${query}`,
      {
        method: 'GET',
        accessToken,
      }
    );
    return res.data ?? [];
  },

  async approvePermissionRequest(
    accessToken: string,
    requestId: number,
    payload: ApprovePermissionRequestPayload
  ): Promise<PermissionRequestItem> {
    const res = await apiRequest<PermissionRequestItem>(
      `/admin/permission-requests/${requestId}/approve`,
      {
        method: 'PATCH',
        accessToken,
        body: payload,
      }
    );
    if (!res.data) {
      throw new Error('Failed to approve permission request.');
    }
    return res.data;
  },

  async rejectPermissionRequest(
    accessToken: string,
    requestId: number,
    decisionReason: string
  ): Promise<PermissionRequestItem> {
    const res = await apiRequest<PermissionRequestItem>(
      `/admin/permission-requests/${requestId}/reject`,
      {
        method: 'PATCH',
        accessToken,
        body: { decisionReason },
      }
    );
    if (!res.data) {
      throw new Error('Failed to reject permission request.');
    }
    return res.data;
  },

  // ---- MODERATOR Self-Service Permissions & Requests ----

  async getMyPermissions(accessToken: string): Promise<MyEffectivePermissionsResponse> {
    const res = await apiRequest<MyEffectivePermissionsResponse>('/admin/permissions/my', {
      method: 'GET',
      accessToken,
    });
    if (!res.data) {
      throw new Error('Unable to load effective permissions.');
    }
    return res.data;
  },

  async listMyPermissionRequests(accessToken: string): Promise<PermissionRequestItem[]> {
    const res = await apiRequest<PermissionRequestItem[]>('/admin/permission-requests/mine', {
      method: 'GET',
      accessToken,
    });
    return res.data ?? [];
  },

  async submitPermissionRequest(
    accessToken: string,
    payload: SubmitPermissionRequestPayload
  ): Promise<PermissionRequestItem> {
    const res = await apiRequest<PermissionRequestItem>('/admin/permission-requests', {
      method: 'POST',
      accessToken,
      body: payload,
    });
    if (!res.data) {
      throw new Error('Failed to submit permission request.');
    }
    return res.data;
  },

  async cancelMyPermissionRequest(
    accessToken: string,
    requestId: number
  ): Promise<PermissionRequestItem> {
    const res = await apiRequest<PermissionRequestItem>(
      `/admin/permission-requests/${requestId}/cancel`,
      {
        method: 'PATCH',
        accessToken,
      }
    );
    if (!res.data) {
      throw new Error('Failed to cancel permission request.');
    }
    return res.data;
  },
};
