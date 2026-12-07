import { FormEvent, useState } from 'react';
import { AlertCircle, CheckCircle2, Lock, RefreshCw, ShieldCheck } from 'lucide-react';
import { PasswordInput } from '../components/PasswordInput';
import { useAdminAuth } from '../context/AdminAuthContext';
import { ApiClientError, getApiBaseUrl } from '../services/apiClient';

export function AdminLoginPage() {
  const {
    login,
    backendHealth,
    backendError,
    recheckBackend,
    setupStatus,
    sessionNotice,
    clearSessionNotice,
  } = useAdminAuth();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [emailError, setEmailError] = useState<string | undefined>(undefined);
  const [passwordError, setPasswordError] = useState<string | undefined>(undefined);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [isCheckingBackend, setIsCheckingBackend] = useState(false);

  const handleRetryBackend = async () => {
    setIsCheckingBackend(true);
    try {
      await recheckBackend();
    } finally {
      setIsCheckingBackend(false);
    }
  };

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setSubmitError(null);
    clearSessionNotice();

    const trimmedEmail = email.trim();
    let valid = true;

    if (!trimmedEmail || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmedEmail)) {
      setEmailError('Enter a valid administrator email address.');
      valid = false;
    } else {
      setEmailError(undefined);
    }

    if (!password) {
      setPasswordError('Password is required.');
      valid = false;
    } else {
      setPasswordError(undefined);
    }

    if (!valid) return;

    setIsSubmitting(true);
    try {
      await login({ email: trimmedEmail, password });
    } catch (err) {
      if (err instanceof ApiClientError) {
        setSubmitError(err.message);
      } else if (err instanceof Error) {
        setSubmitError(err.message);
      } else {
        setSubmitError('Unable to complete administrator sign-in.');
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#F8F9FA] flex flex-col justify-between px-4 py-8 sm:px-6 safe-area-pt safe-area-pb">
      <div className="mx-auto flex w-full max-w-md flex-1 flex-col justify-center">
        {/* Brand Header */}
        <div className="mb-6 text-center">
          <div className="mx-auto mb-3 inline-flex h-12 w-12 items-center justify-center rounded-xl bg-[#D32F2F] text-white shadow-sm">
            <ShieldCheck className="h-6 w-6" aria-hidden="true" />
          </div>
          <div className="flex items-center justify-center gap-2">
            <span className="font-display text-2xl font-extrabold tracking-tight text-[#18181B]">
              OUT<span className="text-[#D32F2F]">BROKER</span>
            </span>
            <span className="rounded-full bg-[#FFEBEE] px-2.5 py-0.5 text-xs font-bold uppercase tracking-wide text-[#D32F2F]">
              ADMIN
            </span>
          </div>
          <p className="mt-1.5 text-sm text-[#52525B]">
            Platform Operations &amp; Property Approval Console
          </p>
        </div>

        {/* Backend Connection Status Pill */}
        <div className="mb-4 flex items-center justify-between rounded-xl border border-[#E4E4E7] bg-white px-3.5 py-2.5 text-xs">
          <div className="flex items-center gap-2 min-w-0">
            {backendHealth ? (
              <>
                <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" aria-hidden="true" />
                <span className="truncate font-medium text-[#18181B]">
                  API Connected ({backendHealth.service} {backendHealth.version ?? ''})
                </span>
              </>
            ) : (
              <>
                <AlertCircle className="h-4 w-4 shrink-0 text-amber-600" aria-hidden="true" />
                <span className="truncate font-medium text-[#52525B]">
                  Backend: {getApiBaseUrl()}
                </span>
              </>
            )}
          </div>
          <button
            type="button"
            onClick={handleRetryBackend}
            disabled={isCheckingBackend}
            className="ml-2 inline-flex min-h-[36px] shrink-0 items-center gap-1 rounded-md px-2.5 py-1 font-semibold text-[#D32F2F] hover:bg-[#FFEBEE] disabled:opacity-50"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${isCheckingBackend ? 'animate-spin' : ''}`} />
            Check
          </button>
        </div>

        {/* Secure Login Card */}
        <div className="rounded-2xl border border-[#E4E4E7] bg-white p-6 shadow-sm sm:p-8">
          <div className="mb-6">
            <h1 className="text-xl font-bold text-[#18181B]">Administrator Sign In</h1>
            <p className="mt-1 text-sm text-[#52525B]">
              Restricted to verified <span className="font-semibold text-[#18181B]">ADMIN</span> accounts. Tenant, Buyer, and Owner logins are not permitted here.
            </p>
          </div>

          {sessionNotice && !submitError && (
            <div
              role="status"
              data-testid="admin-session-notice"
              className="mb-4 flex items-start gap-2.5 rounded-lg border border-amber-300 bg-amber-50 p-3 text-xs font-medium text-amber-950"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-amber-700" aria-hidden="true" />
              <span>{sessionNotice}</span>
            </div>
          )}

          {backendError && !submitError && (
            <div
              role="status"
              className="mb-4 flex items-start gap-2.5 rounded-lg border border-amber-200 bg-amber-50 p-3 text-xs text-amber-900"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-amber-700" aria-hidden="true" />
              <span>{backendError}</span>
            </div>
          )}

          {submitError && (
            <div
              role="alert"
              className="mb-4 flex items-start gap-2.5 rounded-lg border border-red-200 bg-[#FFEBEE] p-3 text-sm text-[#B71C1C]"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-[#D32F2F]" aria-hidden="true" />
              <span>{submitError}</span>
            </div>
          )}

          <form onSubmit={handleSubmit} noValidate className="space-y-4">
            <div className="space-y-1.5">
              <label htmlFor="admin-email" className="block text-sm font-medium text-[#18181B]">
                Administrator Email
              </label>
              <input
                id="admin-email"
                name="email"
                type="email"
                autoComplete="username"
                value={email}
                onChange={(e) => {
                  setEmail(e.target.value);
                  setEmailError(undefined);
                  setSubmitError(null);
                  if (sessionNotice) clearSessionNotice();
                }}
                placeholder="admin@yourdomain.com"
                disabled={isSubmitting}
                aria-invalid={Boolean(emailError)}
                className={`w-full rounded-lg border bg-white px-3.5 py-2.5 text-sm text-[#18181B] placeholder:text-[#A1A1AA] transition focus:outline-none focus:ring-2 ${
                  emailError
                    ? 'border-[#D32F2F] focus:border-[#D32F2F] focus:ring-[#D32F2F]/20'
                    : 'border-[#E4E4E7] focus:border-[#D32F2F] focus:ring-[#D32F2F]/15'
                } disabled:cursor-not-allowed disabled:bg-[#F4F4F5]`}
              />
              {emailError && (
                <p role="alert" className="text-xs font-medium text-[#D32F2F]">
                  {emailError}
                </p>
              )}
            </div>

            <PasswordInput
              id="admin-password"
              label="Password"
              value={password}
              onChange={(val) => {
                setPassword(val);
                setPasswordError(undefined);
                setSubmitError(null);
              }}
              placeholder="Enter administrator password"
              autoComplete="current-password"
              error={passwordError}
              disabled={isSubmitting}
              toggleTestId="admin-login-password-toggle"
            />

            <button
              type="submit"
              disabled={isSubmitting}
              data-testid="admin-login-submit"
              className="mt-2 inline-flex w-full items-center justify-center gap-2 rounded-lg bg-[#D32F2F] px-4 py-2.5 text-sm font-semibold text-white shadow-xs transition hover:bg-[#B71C1C] focus:outline-none focus-visible:ring-2 focus-visible:ring-[#D32F2F] focus-visible:ring-offset-2 disabled:cursor-not-allowed disabled:opacity-60"
            >
              <Lock className="h-4 w-4" aria-hidden="true" />
              {isSubmitting ? 'Verifying Credentials...' : 'Sign In to Admin Console'}
            </button>
          </form>

          {setupStatus?.envManaged && (
            <p className="mt-4 rounded-lg bg-[#F8F9FA] px-3 py-2 text-xs text-[#52525B]">
              Provisioning mode: Environment-managed administrator credentials active on backend.
            </p>
          )}
        </div>
      </div>

      <footer className="mt-6 text-center text-xs text-[#71717A]">
        OUTBROKER Admin Web Dashboard • Protected by Spring Security &amp; In-Memory JWT Sessions
      </footer>
    </div>
  );
}
