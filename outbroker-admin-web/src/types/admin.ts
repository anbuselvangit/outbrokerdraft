export interface ApiEnvelope<T> {
  success: boolean;
  message: string;
  data: T | null;
  errors?: Record<string, string> | null;
  timestamp?: string;
}

export interface HealthPayload {
  status: string;
  service: string;
  version?: string;
  serverTime?: string;
}

export interface SetupStatusResponse {
  setupRequired: boolean;
  envManaged: boolean;
  message: string;
}

export interface AdminProfile {
  id: number;
  fullName: string;
  email: string;
  phone: string;
  role: string;
  status: string;
  city: string;
  createdAt?: string;
}

export interface AdminSessionResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  audience: string;
  admin: AdminProfile;
}

export interface AdminLoginPayload {
  email: string;
  password: string;
}

export interface InitialAdminSetupPayload {
  fullName: string;
  email: string;
  phone: string;
  password: string;
}

export type AdminSectionId =
  | 'dashboard'
  | 'users'
  | 'properties'
  | 'approval_verification'
  | 'pending_properties'
  | 'approved_properties'
  | 'rejected_properties'
  | 'reported_properties'
  | 'analytics'
  | 'activity_logs'
  | 'settings';
