import type {
  AdminDashboardSummary,
  ApprovalHistoryEntry,
  ApprovalQueueItem,
  ApprovalQueueQuery,
  PagedResponse,
  PropertyDocumentItem,
  PropertyReviewDetail,
  SignedDocumentAccess,
} from '../types/admin';
import { ApiClientError, apiRequest, getApiBaseUrl } from './apiClient';

function resolveApiOrigin(): string {
  const base = getApiBaseUrl();
  try {
    return new URL(base).origin;
  } catch {
    return base.replace(/\/api\/v1\/?$/, '');
  }
}

function buildQueryString(params: Record<string, string | number | undefined | null>): string {
  const sp = new URLSearchParams();
  Object.entries(params).forEach(([k, v]) => {
    if (v !== undefined && v !== null && String(v).trim() !== '') {
      sp.set(k, String(v));
    }
  });
  const qs = sp.toString();
  return qs ? `?${qs}` : '';
}

export const adminApprovalApi = {
  async getDashboardSummary(accessToken: string): Promise<AdminDashboardSummary> {
    const envelope = await apiRequest<AdminDashboardSummary>('/admin/dashboard/summary', {
      method: 'GET',
      accessToken,
    });
    if (!envelope.data) {
      throw new Error('Dashboard summary response was empty.');
    }
    return envelope.data;
  },

  async getApprovalQueue(
    accessToken: string,
    query: ApprovalQueueQuery = {}
  ): Promise<PagedResponse<ApprovalQueueItem>> {
    const qs = buildQueryString({
      search: query.search?.trim() || undefined,
      status: query.status && query.status !== 'ALL' ? query.status : undefined,
      propertyType: query.propertyType && query.propertyType !== 'ALL' ? query.propertyType : undefined,
      documentStatus:
        query.documentStatus && query.documentStatus !== 'ALL' ? query.documentStatus : undefined,
      minWaitingHours: query.minWaitingHours && query.minWaitingHours > 0 ? query.minWaitingHours : undefined,
      sort: query.sort ?? 'oldest',
      page: query.page ?? 0,
      size: query.size ?? 10,
    });
    const envelope = await apiRequest<PagedResponse<ApprovalQueueItem>>(`/admin/properties${qs}`, {
      method: 'GET',
      accessToken,
    });
    if (!envelope.data) {
      throw new Error('Approval queue response was empty.');
    }
    return envelope.data;
  },

  async getPropertyDetail(accessToken: string, propertyId: number): Promise<PropertyReviewDetail> {
    const envelope = await apiRequest<PropertyReviewDetail>(`/admin/properties/${propertyId}`, {
      method: 'GET',
      accessToken,
    });
    if (!envelope.data) {
      throw new Error('Property review details not found.');
    }
    return envelope.data;
  },

  /**
   * Streams an uploaded house photograph with the Admin Bearer token and cache: 'no-store'
   * so private PENDING_APPROVAL house photos render securely inside the Review Dossier.
   * Caller MUST revoke the returned object URL via URL.revokeObjectURL on cleanup/unmount.
   */
  async fetchPropertyImageBlobUrl(
    accessToken: string,
    imageUrl: string,
    signal?: AbortSignal
  ): Promise<string> {
    const trimmed = imageUrl.trim();
    const resolvedUrl =
      trimmed.startsWith('http://') || trimmed.startsWith('https://')
        ? trimmed
        : `${resolveApiOrigin()}${trimmed.startsWith('/') ? trimmed : `/${trimmed}`}`;

    const response = await fetch(resolvedUrl, {
      method: 'GET',
      credentials: 'include',
      cache: 'no-store',
      signal,
      headers: {
        Accept: 'image/jpeg,image/png,image/webp,image/*',
        Authorization: `Bearer ${accessToken}`,
      },
    });

    if (!response.ok) {
      throw new ApiClientError(
        `Unable to load property house photo (HTTP ${response.status}).`,
        response.status
      );
    }

    const blob = await response.blob();
    return URL.createObjectURL(blob);
  },

  async startReview(
    accessToken: string,
    propertyId: number,
    expectedVersion?: number
  ): Promise<PropertyReviewDetail> {
    const envelope = await apiRequest<PropertyReviewDetail>(
      `/admin/properties/${propertyId}/start-review`,
      {
        method: 'PATCH',
        accessToken,
        body: { expectedVersion },
      }
    );
    if (!envelope.data) {
      throw new Error('Start review response was empty.');
    }
    return envelope.data;
  },

  async assignAdmin(
    accessToken: string,
    propertyId: number,
    adminId?: number,
    expectedVersion?: number
  ): Promise<PropertyReviewDetail> {
    const envelope = await apiRequest<PropertyReviewDetail>(
      `/admin/properties/${propertyId}/assign`,
      {
        method: 'PATCH',
        accessToken,
        body: { adminId, expectedVersion },
      }
    );
    if (!envelope.data) {
      throw new Error('Assign administrator response was empty.');
    }
    return envelope.data;
  },

  async approveProperty(
    accessToken: string,
    propertyId: number,
    note: string,
    expectedVersion?: number
  ): Promise<PropertyReviewDetail> {
    const envelope = await apiRequest<PropertyReviewDetail>(
      `/admin/properties/${propertyId}/approve`,
      {
        method: 'PATCH',
        accessToken,
        body: { note, expectedVersion },
      }
    );
    if (!envelope.data) {
      throw new Error('Approve property response was empty.');
    }
    return envelope.data;
  },

  async rejectProperty(
    accessToken: string,
    propertyId: number,
    note: string,
    expectedVersion?: number
  ): Promise<PropertyReviewDetail> {
    const envelope = await apiRequest<PropertyReviewDetail>(
      `/admin/properties/${propertyId}/reject`,
      {
        method: 'PATCH',
        accessToken,
        body: { note, expectedVersion },
      }
    );
    if (!envelope.data) {
      throw new Error('Reject property response was empty.');
    }
    return envelope.data;
  },

  async requestChanges(
    accessToken: string,
    propertyId: number,
    note: string,
    expectedVersion?: number
  ): Promise<PropertyReviewDetail> {
    const envelope = await apiRequest<PropertyReviewDetail>(
      `/admin/properties/${propertyId}/request-changes`,
      {
        method: 'PATCH',
        accessToken,
        body: { note, expectedVersion },
      }
    );
    if (!envelope.data) {
      throw new Error('Request changes response was empty.');
    }
    return envelope.data;
  },

  async suspendProperty(
    accessToken: string,
    propertyId: number,
    note: string,
    expectedVersion?: number
  ): Promise<PropertyReviewDetail> {
    const envelope = await apiRequest<PropertyReviewDetail>(
      `/admin/properties/${propertyId}/suspend`,
      {
        method: 'PATCH',
        accessToken,
        body: { note, expectedVersion },
      }
    );
    if (!envelope.data) {
      throw new Error('Suspend property response was empty.');
    }
    return envelope.data;
  },

  async reactivateProperty(
    accessToken: string,
    propertyId: number,
    note: string,
    expectedVersion?: number
  ): Promise<PropertyReviewDetail> {
    const envelope = await apiRequest<PropertyReviewDetail>(
      `/admin/properties/${propertyId}/reactivate`,
      {
        method: 'PATCH',
        accessToken,
        body: { note, expectedVersion },
      }
    );
    if (!envelope.data) {
      throw new Error('Reactivate property response was empty.');
    }
    return envelope.data;
  },

  async softDeleteProperty(
    accessToken: string,
    propertyId: number,
    note: string,
    expectedVersion?: number
  ): Promise<PropertyReviewDetail> {
    const envelope = await apiRequest<PropertyReviewDetail>(
      `/admin/properties/${propertyId}`,
      {
        method: 'DELETE',
        accessToken,
        body: { note, expectedVersion },
      }
    );
    if (!envelope.data) {
      throw new Error('Archive property response was empty.');
    }
    return envelope.data;
  },

  async getApprovalHistory(
    accessToken: string,
    propertyId: number
  ): Promise<ApprovalHistoryEntry[]> {
    const envelope = await apiRequest<ApprovalHistoryEntry[]>(
      `/admin/properties/${propertyId}/history`,
      {
        method: 'GET',
        accessToken,
      }
    );
    return envelope.data ?? [];
  },

  async getSignedDocumentAccess(
    accessToken: string,
    documentId: number
  ): Promise<SignedDocumentAccess> {
    const envelope = await apiRequest<SignedDocumentAccess>(
      `/admin/documents/${documentId}/access`,
      {
        method: 'GET',
        accessToken,
      }
    );
    if (!envelope.data) {
      throw new Error('Unable to obtain signed document access.');
    }
    return envelope.data;
  },

  async verifyDocument(
    accessToken: string,
    documentId: number,
    remarks?: string
  ): Promise<PropertyDocumentItem> {
    const envelope = await apiRequest<PropertyDocumentItem>(
      `/admin/documents/${documentId}/verify`,
      {
        method: 'PATCH',
        accessToken,
        body: { remarks },
      }
    );
    if (!envelope.data) {
      throw new Error('Document verification response was empty.');
    }
    return envelope.data;
  },

  async rejectDocument(
    accessToken: string,
    documentId: number,
    reason: string,
    remarks?: string
  ): Promise<PropertyDocumentItem> {
    const envelope = await apiRequest<PropertyDocumentItem>(
      `/admin/documents/${documentId}/reject`,
      {
        method: 'PATCH',
        accessToken,
        body: { reason, remarks },
      }
    );
    if (!envelope.data) {
      throw new Error('Document rejection response was empty.');
    }
    return envelope.data;
  },

  async requestDocumentResubmission(
    accessToken: string,
    documentId: number,
    reason: string,
    remarks?: string
  ): Promise<PropertyDocumentItem> {
    const envelope = await apiRequest<PropertyDocumentItem>(
      `/admin/documents/${documentId}/request-resubmission`,
      {
        method: 'PATCH',
        accessToken,
        body: { reason, remarks },
      }
    );
    if (!envelope.data) {
      throw new Error('Document resubmission request response was empty.');
    }
    return envelope.data;
  },
};
