import type {
  AdminActivityLogRow,
  AdminAnalyticsData,
  AdminUserRow,
  PagedResponse,
  PropertyReportRow,
  SystemSettingItem,
} from '../types/admin';
import { apiRequest } from './apiClient';

function buildQuery(params: Record<string, string | number | undefined | null>): string {
  const sp = new URLSearchParams();
  Object.entries(params).forEach(([k, v]) => {
    if (v !== undefined && v !== null && String(v).trim() !== '') {
      sp.set(k, String(v));
    }
  });
  const qs = sp.toString();
  return qs ? `?${qs}` : '';
}

export const adminGovernanceApi = {
  async listUsers(
    accessToken: string,
    query: { search?: string; role?: string; status?: string; page?: number; size?: number } = {}
  ): Promise<PagedResponse<AdminUserRow>> {
    const qs = buildQuery({
      search: query.search?.trim() || undefined,
      role: query.role && query.role !== 'ALL' ? query.role : undefined,
      status: query.status && query.status !== 'ALL' ? query.status : undefined,
      page: query.page ?? 0,
      size: query.size ?? 15,
    });
    const envelope = await apiRequest<PagedResponse<AdminUserRow>>(`/admin/users${qs}`, {
      method: 'GET',
      accessToken,
    });
    if (!envelope.data) throw new Error('User directory payload missing.');
    return envelope.data;
  },

  async updateUserStatus(
    accessToken: string,
    userId: number,
    status: 'ACTIVE' | 'SUSPENDED',
    reason: string
  ): Promise<AdminUserRow> {
    const envelope = await apiRequest<AdminUserRow>(`/admin/users/${userId}/status`, {
      method: 'PATCH',
      accessToken,
      body: { status, reason },
    });
    if (!envelope.data) throw new Error('User status update returned no payload.');
    return envelope.data;
  },

  async listReports(
    accessToken: string,
    query: { status?: string; page?: number; size?: number } = {}
  ): Promise<PagedResponse<PropertyReportRow>> {
    const qs = buildQuery({
      status: query.status && query.status !== 'ALL' ? query.status : undefined,
      page: query.page ?? 0,
      size: query.size ?? 15,
    });
    const envelope = await apiRequest<PagedResponse<PropertyReportRow>>(`/admin/reports${qs}`, {
      method: 'GET',
      accessToken,
    });
    if (!envelope.data) throw new Error('Property reports payload missing.');
    return envelope.data;
  },

  async resolveReport(
    accessToken: string,
    reportId: number,
    payload: { status: 'RESOLVED' | 'DISMISSED'; resolutionNote: string; suspendListing: boolean }
  ): Promise<PropertyReportRow> {
    const envelope = await apiRequest<PropertyReportRow>(`/admin/reports/${reportId}/resolve`, {
      method: 'PATCH',
      accessToken,
      body: payload,
    });
    if (!envelope.data) throw new Error('Resolve report returned no payload.');
    return envelope.data;
  },

  async getAnalytics(accessToken: string): Promise<AdminAnalyticsData> {
    const envelope = await apiRequest<AdminAnalyticsData>('/admin/analytics', {
      method: 'GET',
      accessToken,
    });
    if (!envelope.data) throw new Error('Platform analytics payload missing.');
    return envelope.data;
  },

  async listActivityLogs(
    accessToken: string,
    query: {
      actionType?: string;
      targetType?: string;
      search?: string;
      page?: number;
      size?: number;
    } = {}
  ): Promise<PagedResponse<AdminActivityLogRow>> {
    const qs = buildQuery({
      actionType: query.actionType && query.actionType !== 'ALL' ? query.actionType : undefined,
      targetType: query.targetType && query.targetType !== 'ALL' ? query.targetType : undefined,
      search: query.search?.trim() || undefined,
      page: query.page ?? 0,
      size: query.size ?? 20,
    });
    const envelope = await apiRequest<PagedResponse<AdminActivityLogRow>>(
      `/admin/activity-logs${qs}`,
      {
        method: 'GET',
        accessToken,
      }
    );
    if (!envelope.data) throw new Error('Activity logs payload missing.');
    return envelope.data;
  },

  async listSettings(accessToken: string): Promise<SystemSettingItem[]> {
    const envelope = await apiRequest<SystemSettingItem[]>('/admin/settings', {
      method: 'GET',
      accessToken,
    });
    return envelope.data ?? [];
  },

  async updateSetting(
    accessToken: string,
    key: string,
    settingValue: string
  ): Promise<SystemSettingItem> {
    const envelope = await apiRequest<SystemSettingItem>(`/admin/settings/${encodeURIComponent(key)}`, {
      method: 'PUT',
      accessToken,
      body: { settingValue },
    });
    if (!envelope.data) throw new Error('Setting update returned no payload.');
    return envelope.data;
  },
};
