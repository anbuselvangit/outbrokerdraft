import { FormEvent, useState } from 'react';
import { AlertCircle, ShieldAlert, ShieldCheck } from 'lucide-react';
import { PasswordInput } from '../components/PasswordInput';
import { useAdminAuth } from '../context/AdminAuthContext';
import { ApiClientError } from '../services/apiClient';

/**
 * Rendered ONLY when the backend explicitly reports setupRequired === true
 * (zero Admin accounts exist, env credentials are unset, and OUTBROKER_ADMIN_SETUP_SECRET is enabled).
 */
export function AdminSetupPage() {
  const { claimInitialAdmin } = useAdminAuth();

  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [phone, setPhone] = useState('');
  const [setupSecret, setSetupSecret] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);

    if (fullName.trim().length < 2) {
      setError('Administrator full name must be at least 2 characters.');
      return;
    }
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) {
      setError('Enter a valid administrator email address.');
      return;
    }
    if (phone.replace(/\D/g, '').length < 10) {
      setError('Enter a valid 10-digit contact phone number.');
      return;
    }
    if (password.length < 8) {
      setError('Administrator password must be at least 8 characters.');
      return;
    }
    if (password !== confirmPassword) {
      setError('Passwords do not match.');
      return;
    }

    setIsSubmitting(true);
    try {
      await claimInitialAdmin({
        fullName: fullName.trim(),
        email: email.trim(),
        phone: phone.trim(),
        password,
        setupSecret: setupSecret.trim() || undefined,
      });
    } catch (err) {
      if (err instanceof ApiClientError) {
        setError(err.message);
      } else if (err instanceof Error) {
        setError(err.message);
      } else {
        setError('Initial administrator setup failed.');
      }
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#F8F9FA] flex items-center justify-center px-4 py-10">
      <div className="w-full max-w-lg rounded-2xl border border-[#E4E4E7] bg-white p-6 shadow-sm sm:p-8">
        <div className="mb-6 flex items-start gap-3">
          <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-[#D32F2F] text-white">
            <ShieldCheck className="h-6 w-6" aria-hidden="true" />
          </div>
          <div>
            <span className="inline-block rounded-full bg-[#FFEBEE] px-2.5 py-0.5 text-xs font-bold uppercase tracking-wide text-[#D32F2F]">
              Secret-Protected One-Time Setup
            </span>
            <h1 className="mt-1 text-xl font-bold text-[#18181B]">
              Create Initial OUTBROKER Administrator
            </h1>
            <p className="mt-1 text-sm text-[#52525B]">
              Provide the deployment setup secret to claim the sole Administrator account. This route locks permanently once claimed.
            </p>
          </div>
        </div>

        <div className="mb-5 flex items-start gap-2.5 rounded-lg border border-amber-200 bg-amber-50 p-3 text-xs text-amber-900">
          <ShieldAlert className="mt-0.5 h-4 w-4 shrink-0 text-amber-700" aria-hidden="true" />
          <span>
            Recommended for production: set <code className="font-mono font-semibold">OUTBROKER_ADMIN_EMAIL</code> and{' '}
            <code className="font-mono font-semibold">OUTBROKER_ADMIN_PASSWORD</code> in Railway variables and leave setup disabled.
          </span>
        </div>

        {error && (
          <div
            role="alert"
            className="mb-4 flex items-start gap-2.5 rounded-lg border border-red-200 bg-[#FFEBEE] p-3 text-sm text-[#B71C1C]"
          >
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-[#D32F2F]" aria-hidden="true" />
            <span>{error}</span>
          </div>
        )}

        <form onSubmit={handleSubmit} noValidate className="space-y-4">
          <PasswordInput
            id="setup-secret"
            label="Deployment Setup Secret (X-Admin-Setup-Secret)"
            value={setupSecret}
            onChange={setSetupSecret}
            placeholder="Enter server-configured setup secret"
            autoComplete="off"
            disabled={isSubmitting}
            toggleTestId="setup-secret-toggle"
          />

          <div className="space-y-1.5">
            <label htmlFor="setup-name" className="block text-sm font-medium text-[#18181B]">
              Full Name
            </label>
            <input
              id="setup-name"
              type="text"
              value={fullName}
              onChange={(e) => setFullName(e.target.value)}
              placeholder="Platform Operations Admin"
              disabled={isSubmitting}
              className="w-full rounded-lg border border-[#E4E4E7] bg-white px-3.5 py-2.5 text-sm text-[#18181B] focus:border-[#D32F2F] focus:outline-none focus:ring-2 focus:ring-[#D32F2F]/15"
            />
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div className="space-y-1.5">
              <label htmlFor="setup-email" className="block text-sm font-medium text-[#18181B]">
                Admin Email
              </label>
              <input
                id="setup-email"
                type="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="admin@yourdomain.com"
                disabled={isSubmitting}
                className="w-full rounded-lg border border-[#E4E4E7] bg-white px-3.5 py-2.5 text-sm text-[#18181B] focus:border-[#D32F2F] focus:outline-none focus:ring-2 focus:ring-[#D32F2F]/15"
              />
            </div>

            <div className="space-y-1.5">
              <label htmlFor="setup-phone" className="block text-sm font-medium text-[#18181B]">
                Contact Phone
              </label>
              <input
                id="setup-phone"
                type="tel"
                value={phone}
                onChange={(e) => setPhone(e.target.value)}
                placeholder="+91 9876543210"
                disabled={isSubmitting}
                className="w-full rounded-lg border border-[#E4E4E7] bg-white px-3.5 py-2.5 text-sm text-[#18181B] focus:border-[#D32F2F] focus:outline-none focus:ring-2 focus:ring-[#D32F2F]/15"
              />
            </div>
          </div>

          <PasswordInput
            id="setup-password"
            label="Admin Password (min 8 characters)"
            value={password}
            onChange={setPassword}
            placeholder="Choose a strong password"
            autoComplete="new-password"
            disabled={isSubmitting}
            toggleTestId="setup-password-toggle"
          />

          <PasswordInput
            id="setup-confirm-password"
            label="Confirm Password"
            value={confirmPassword}
            onChange={setConfirmPassword}
            placeholder="Re-enter password"
            autoComplete="new-password"
            disabled={isSubmitting}
            toggleTestId="setup-confirm-password-toggle"
          />

          <button
            type="submit"
            disabled={isSubmitting}
            data-testid="admin-setup-submit"
            className="mt-2 inline-flex w-full items-center justify-center gap-2 rounded-lg bg-[#D32F2F] px-4 py-2.5 text-sm font-semibold text-white transition hover:bg-[#B71C1C] disabled:opacity-60"
          >
            {isSubmitting ? 'Creating Administrator...' : 'Claim Initial Admin Account'}
          </button>
        </form>
      </div>
    </div>
  );
}
