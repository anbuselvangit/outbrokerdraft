import type {
  AdminVerificationSubmission,
  VerificationStatusFilter,
} from '../types/admin';
import { ApiClientError, apiRequest, getApiBaseUrl } from './apiClient';

export async function listVerificationSubmissions(
  accessToken: string,
  status: VerificationStatusFilter = 'PENDING_ADMIN_REVIEW'
): Promise<AdminVerificationSubmission[]> {
  const query = status && status !== 'ALL' ? `?status=${encodeURIComponent(status)}` : '?status=ALL';
  const res = await apiRequest<AdminVerificationSubmission[]>(`/admin/verifications${query}`, {
    method: 'GET',
    accessToken,
  });
  return res.data ?? [];
}

export async function getVerificationSubmission(
  accessToken: string,
  submissionId: number
): Promise<AdminVerificationSubmission> {
  const res = await apiRequest<AdminVerificationSubmission>(`/admin/verifications/${submissionId}`, {
    method: 'GET',
    accessToken,
  });
  if (!res.data) {
    throw new ApiClientError('Verification submission details were empty.', 500);
  }
  return res.data;
}

/**
 * Streams a private verification JPEG photo using the authenticated admin Bearer token
 * and cache: 'no-store' so private photos are never served from public URLs or browser cache.
 * Caller MUST call URL.revokeObjectURL(url) on cleanup/logout.
 */
export async function fetchPrivateVerificationPhotoBlobUrl(
  accessToken: string,
  submissionId: number,
  signal?: AbortSignal
): Promise<string> {
  const url = `${getApiBaseUrl()}/admin/verifications/${submissionId}/photo`;
  const response = await fetch(url, {
    method: 'GET',
    credentials: 'include',
    cache: 'no-store',
    signal,
    headers: {
      Accept: 'image/jpeg',
      Authorization: `Bearer ${accessToken}`,
    },
  });

  if (!response.ok) {
    if (response.status === 401) {
      throw new ApiClientError('Administrator session expired while loading verification photo.', 401);
    }
    if (response.status === 403) {
      throw new ApiClientError('Access denied: only the designated administrator can view verification photos.', 403);
    }
    throw new ApiClientError(`Unable to stream private verification photo (HTTP ${response.status}).`, response.status);
  }

  const blob = await response.blob();
  return URL.createObjectURL(blob);
}

export async function approveVerificationSubmission(
  accessToken: string,
  submissionId: number,
  note?: string
): Promise<AdminVerificationSubmission> {
  const res = await apiRequest<AdminVerificationSubmission>(
    `/admin/verifications/${submissionId}/approve`,
    {
      method: 'PATCH',
      accessToken,
      body: { note: note?.trim() || '' },
    }
  );
  if (!res.data) {
    throw new ApiClientError('Failed to parse approved verification submission.', 500);
  }
  return res.data;
}

export async function rejectVerificationSubmission(
  accessToken: string,
  submissionId: number,
  reason: string
): Promise<AdminVerificationSubmission> {
  const res = await apiRequest<AdminVerificationSubmission>(
    `/admin/verifications/${submissionId}/reject`,
    {
      method: 'PATCH',
      accessToken,
      body: { note: reason.trim() },
    }
  );
  if (!res.data) {
    throw new ApiClientError('Failed to parse rejected verification submission.', 500);
  }
  return res.data;
}
