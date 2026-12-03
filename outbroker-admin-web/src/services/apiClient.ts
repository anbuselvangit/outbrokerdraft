import type { ApiEnvelope } from '../types/admin';

const DEFAULT_BASE_URL = 'http://localhost:8080/api/v1';

export function getApiBaseUrl(): string {
  const configured = import.meta.env.VITE_API_BASE_URL as string | undefined;
  const raw = (configured && configured.trim().length > 0 ? configured.trim() : DEFAULT_BASE_URL);
  return raw.replace(/\/+$/, '');
}

export class ApiClientError extends Error {
  readonly status: number;
  readonly fieldErrors?: Record<string, string>;

  constructor(message: string, status: number, fieldErrors?: Record<string, string>) {
    super(message);
    this.name = 'ApiClientError';
    this.status = status;
    this.fieldErrors = fieldErrors;
  }
}

interface RequestOptions extends Omit<RequestInit, 'body'> {
  body?: unknown;
  accessToken?: string | null;
}

export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<ApiEnvelope<T>> {
  const { body, accessToken, headers, ...rest } = options;
  const normalizedPath = path.startsWith('/') ? path : `/${path}`;
  const url = `${getApiBaseUrl()}${normalizedPath}`;

  const requestHeaders: Record<string, string> = {
    Accept: 'application/json',
    ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}),
    ...(accessToken ? { Authorization: `Bearer ${accessToken}` } : {}),
    ...(headers as Record<string, string> | undefined),
  };

  let response: Response;
  try {
    response = await fetch(url, {
      ...rest,
      headers: requestHeaders,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new ApiClientError(
      'Unable to reach the OUTBROKER Spring Boot backend. Ensure the server is running and CORS allows this origin.',
      0
    );
  }

  let parsed: ApiEnvelope<T> | null = null;
  try {
    parsed = (await response.json()) as ApiEnvelope<T>;
  } catch {
    parsed = null;
  }

  if (!response.ok || (parsed && parsed.success === false)) {
    const message =
      parsed?.message ||
      (response.status === 401
        ? 'Your administrator session has expired. Please sign in again.'
        : response.status === 403
          ? 'Access denied. Administrator role is required.'
          : `Request failed with HTTP ${response.status}.`);
    throw new ApiClientError(message, response.status, parsed?.errors ?? undefined);
  }

  if (!parsed) {
    throw new ApiClientError('Unexpected empty response from backend API.', response.status);
  }

  return parsed;
}
