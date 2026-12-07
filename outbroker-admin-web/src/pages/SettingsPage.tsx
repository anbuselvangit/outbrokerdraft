import { type FormEvent, useCallback, useEffect, useState } from 'react';
import {
  AlertCircle,
  CheckCircle2,
  Eye,
  EyeOff,
  KeyRound,
  RefreshCw,
  Save,
  Settings,
} from 'lucide-react';
import { useAdminAuth } from '../context/AdminAuthContext';
import { useActiveOperationGuard } from '../context/AdminOperationGuardContext';
import { adminGovernanceApi } from '../services/adminGovernanceApi';
import type { SystemSettingItem } from '../types/admin';
import { formatExactUtc } from '../utils/dateFormat';

export function SettingsPage({ refreshSignal }: { refreshSignal: number }) {
  const { accessToken, admin, changePassword } = useAdminAuth();
  const [settings, setSettings] = useState<SystemSettingItem[]>([]);
  const [draftValues, setDraftValues] = useState<Record<string, string>>({});
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [savingKey, setSavingKey] = useState<string | null>(null);
  const [settingNotice, setSettingNotice] = useState<string | null>(null);

  // Admin Password Rotation state
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showPasswords, setShowPasswords] = useState(false);
  const [pwdError, setPwdError] = useState<string | null>(null);
  const [pwdSuccess, setPwdSuccess] = useState<string | null>(null);
  const [isRotating, setIsRotating] = useState(false);

  useActiveOperationGuard(
    savingKey !== null || isRotating,
    'Platform settings or password rotation'
  );

  const loadSettings = useCallback(async () => {
    if (!accessToken) return;
    setIsLoading(true);
    setError(null);
    try {
      const items = await adminGovernanceApi.listSettings(accessToken);
      setSettings(items);
      const nextDraft: Record<string, string> = {};
      items.forEach((item) => {
        nextDraft[item.settingKey] = item.settingValue;
      });
      setDraftValues(nextDraft);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to fetch platform settings.');
    } finally {
      setIsLoading(false);
    }
  }, [accessToken]);

  useEffect(() => {
    void loadSettings();
  }, [loadSettings, refreshSignal]);

  const handleSaveSetting = async (item: SystemSettingItem) => {
    if (!accessToken) return;
    const rawVal = (draftValues[item.settingKey] ?? '').trim();
    if (item.valueType === 'INTEGER' && !/^\d+$/.test(rawVal)) {
      setError(`Setting "${item.settingKey}" requires a positive whole number.`);
      return;
    }
    if (item.valueType === 'BOOLEAN' && rawVal !== 'true' && rawVal !== 'false') {
      setError(`Setting "${item.settingKey}" must be true or false.`);
      return;
    }

    setSavingKey(item.settingKey);
    setError(null);
    setSettingNotice(null);
    try {
      const updated = await adminGovernanceApi.updateSetting(accessToken, item.settingKey, rawVal);
      setSettings((prev) =>
        prev.map((s) => (s.settingKey === updated.settingKey ? updated : s))
      );
      setSettingNotice(
        `Saved "${updated.settingKey}" = ${updated.settingValue} and recorded change in immutable audit log.`
      );
    } catch (err) {
      setError(err instanceof Error ? err.message : `Unable to save ${item.settingKey}.`);
    } finally {
      setSavingKey(null);
    }
  };

  const handlePasswordRotation = async (e: FormEvent) => {
    e.preventDefault();
    setPwdError(null);
    setPwdSuccess(null);

    if (currentPassword.length < 8) {
      setPwdError('Enter your current administrator password.');
      return;
    }
    if (newPassword.length < 12) {
      setPwdError('New administrator password must be at least 12 characters long.');
      return;
    }
    if (newPassword !== confirmPassword) {
      setPwdError('New password and confirmation do not match.');
      return;
    }
    if (newPassword === currentPassword) {
      setPwdError('New password must be different from your current password.');
      return;
    }

    setIsRotating(true);
    try {
      await changePassword(currentPassword, newPassword);
      setCurrentPassword('');
      setNewPassword('');
      setConfirmPassword('');
      setPwdSuccess(
        'Administrator password rotated successfully. Previous refresh tokens were revoked and your active session was refreshed.'
      );
    } catch (err) {
      setPwdError(err instanceof Error ? err.message : 'Unable to rotate administrator password.');
    } finally {
      setIsRotating(false);
    }
  };

  return (
    <div className="space-y-6" data-testid="settings-page">
      {/* Platform Governance Settings */}
      <section className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <span className="inline-flex items-center gap-1.5 rounded-full bg-[#FFEBEE] px-2.5 py-0.5 text-xs font-bold uppercase tracking-wide text-[#D32F2F]">
              <Settings className="h-3.5 w-3.5" aria-hidden="true" />
              Database-Backed Policy Controls
            </span>
            <h2 className="mt-1 text-xl font-bold text-[#18181B]">
              Platform &amp; Verification Settings
            </h2>
            <p className="text-xs text-[#52525B]">
              Changes persist directly to <code className="font-mono">system_settings</code> and are recorded in the immutable admin audit trail.
            </p>
          </div>
          <button
            type="button"
            onClick={() => void loadSettings()}
            disabled={isLoading}
            className="inline-flex items-center gap-1.5 rounded-lg border border-[#E4E4E7] bg-white px-3.5 py-2 text-xs font-semibold text-[#18181B] hover:border-[#D32F2F]"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${isLoading ? 'animate-spin' : ''}`} />
            Reload
          </button>
        </div>

        {settingNotice && (
          <div
            role="status"
            data-testid="setting-save-notice"
            className="mt-4 flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-2.5 text-xs font-medium text-emerald-800"
          >
            <CheckCircle2 className="h-4 w-4 shrink-0" />
            <span>{settingNotice}</span>
          </div>
        )}

        {error && (
          <div
            role="alert"
            className="mt-4 flex items-center gap-2 rounded-xl border border-red-200 bg-[#FFEBEE] px-4 py-2.5 text-xs font-semibold text-[#B71C1C]"
          >
            <AlertCircle className="h-4 w-4 shrink-0 text-[#D32F2F]" />
            <span>{error}</span>
          </div>
        )}

        <div className="mt-5 divide-y divide-[#E4E4E7]">
          {isLoading ? (
            <div className="space-y-3 py-4">
              {Array.from({ length: 4 }).map((_, i) => (
                <div key={i} className="h-12 animate-pulse rounded-lg bg-[#F4F4F5]" />
              ))}
            </div>
          ) : settings.length === 0 ? (
            <p className="py-6 text-center text-sm text-[#52525B]">
              No system settings rows found in database.
            </p>
          ) : (
            settings.map((item) => {
              const currentDraft = draftValues[item.settingKey] ?? item.settingValue;
              const isDirty = currentDraft !== item.settingValue;
              return (
                <div
                  key={item.settingKey}
                  className="flex flex-col gap-3 py-4 sm:flex-row sm:items-center sm:justify-between"
                >
                  <div className="max-w-xl">
                    <div className="flex items-center gap-2">
                      <span className="font-mono text-xs font-bold text-[#18181B]">
                        {item.settingKey}
                      </span>
                      <span className="rounded bg-[#F4F4F5] px-1.5 py-0.5 text-[10px] font-semibold text-[#52525B]">
                        {item.valueType}
                      </span>
                    </div>
                    <p className="mt-0.5 text-xs text-[#52525B]">{item.description}</p>
                    <p className="mt-0.5 font-mono text-[10px] text-[#71717A]">
                      Last updated: {formatExactUtc(item.updatedAt)}
                    </p>
                  </div>

                  <div className="flex items-center gap-2">
                    {item.valueType === 'BOOLEAN' ? (
                      <select
                        aria-label={item.settingKey}
                        value={currentDraft}
                        onChange={(e) =>
                          setDraftValues((prev) => ({
                            ...prev,
                            [item.settingKey]: e.target.value,
                          }))
                        }
                        data-testid={`setting-input-${item.settingKey}`}
                        className="rounded-lg border border-[#E4E4E7] bg-white px-3 py-1.5 text-xs font-semibold text-[#18181B]"
                      >
                        <option value="true">true</option>
                        <option value="false">false</option>
                      </select>
                    ) : (
                      <input
                        type={item.valueType === 'INTEGER' ? 'number' : 'text'}
                        aria-label={item.settingKey}
                        value={currentDraft}
                        onChange={(e) =>
                          setDraftValues((prev) => ({
                            ...prev,
                            [item.settingKey]: e.target.value,
                          }))
                        }
                        data-testid={`setting-input-${item.settingKey}`}
                        className="w-36 rounded-lg border border-[#E4E4E7] px-3 py-1.5 text-xs font-semibold text-[#18181B] focus:border-[#D32F2F] focus:outline-none"
                      />
                    )}
                    <button
                      type="button"
                      disabled={!isDirty || savingKey === item.settingKey}
                      onClick={() => void handleSaveSetting(item)}
                      data-testid={`setting-save-${item.settingKey}`}
                      className="inline-flex items-center gap-1 rounded-lg bg-[#D32F2F] px-3 py-1.5 text-xs font-semibold text-white hover:bg-[#B71C1C] disabled:opacity-45"
                    >
                      <Save className="h-3.5 w-3.5" />
                      {savingKey === item.settingKey ? 'Saving...' : 'Save'}
                    </button>
                  </div>
                </div>
              );
            })
          )}
        </div>
      </section>

      {/* Single-Administrator Credential Rotation */}
      <section
        className="rounded-2xl border border-[#E4E4E7] bg-white p-5 shadow-xs"
        data-testid="admin-password-rotation-card"
      >
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-[#E4E4E7] pb-3">
          <div className="flex items-center gap-2">
            <KeyRound className="h-4 w-4 text-[#D32F2F]" aria-hidden="true" />
            <h3 className="text-base font-bold text-[#18181B]">
              Administrator Password Rotation
            </h3>
          </div>
          {admin?.mustChangePassword && (
            <span
              data-testid="settings-rotation-required-badge"
              className="rounded-full bg-amber-100 px-2.5 py-0.5 text-xs font-bold text-amber-900"
            >
              Initial Rotation Required
            </span>
          )}
        </div>

        <p className="mt-2 text-xs text-[#52525B]">
          Signed in as <strong className="text-[#18181B]">{admin?.email}</strong>. Rotating your password hashes the new credential with BCrypt, revokes prior refresh tokens, and clears the bootstrap password flag.
        </p>

        <form onSubmit={handlePasswordRotation} className="mt-4 max-w-lg space-y-3">
          <div>
            <label htmlFor="current-admin-password" className="block text-xs font-semibold text-[#18181B]">
              Current Password
            </label>
            <input
              id="current-admin-password"
              type={showPasswords ? 'text' : 'password'}
              value={currentPassword}
              onChange={(e) => setCurrentPassword(e.target.value)}
              data-testid="current-password-input"
              required
              className="mt-1 w-full rounded-lg border border-[#E4E4E7] px-3 py-2 text-sm text-[#18181B] focus:border-[#D32F2F] focus:outline-none"
            />
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <div>
              <label htmlFor="new-admin-password" className="block text-xs font-semibold text-[#18181B]">
                New Password (min 12 chars)
              </label>
              <input
                id="new-admin-password"
                type={showPasswords ? 'text' : 'password'}
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
                data-testid="new-password-input"
                required
                className="mt-1 w-full rounded-lg border border-[#E4E4E7] px-3 py-2 text-sm text-[#18181B] focus:border-[#D32F2F] focus:outline-none"
              />
            </div>
            <div>
              <label htmlFor="confirm-admin-password" className="block text-xs font-semibold text-[#18181B]">
                Confirm New Password
              </label>
              <input
                id="confirm-admin-password"
                type={showPasswords ? 'text' : 'password'}
                value={confirmPassword}
                onChange={(e) => setConfirmPassword(e.target.value)}
                data-testid="confirm-password-input"
                required
                className="mt-1 w-full rounded-lg border border-[#E4E4E7] px-3 py-2 text-sm text-[#18181B] focus:border-[#D32F2F] focus:outline-none"
              />
            </div>
          </div>

          <div className="flex items-center justify-between pt-1">
            <button
              type="button"
              onClick={() => setShowPasswords((v) => !v)}
              className="inline-flex items-center gap-1.5 text-xs font-semibold text-[#52525B] hover:text-[#18181B]"
            >
              {showPasswords ? <EyeOff className="h-3.5 w-3.5" /> : <Eye className="h-3.5 w-3.5" />}
              {showPasswords ? 'Hide passwords' : 'Show passwords'}
            </button>

            <button
              type="submit"
              disabled={isRotating}
              data-testid="rotate-password-submit-btn"
              className="inline-flex items-center gap-1.5 rounded-lg bg-[#D32F2F] px-4 py-2 text-xs font-semibold text-white hover:bg-[#B71C1C] disabled:opacity-60"
            >
              <KeyRound className="h-3.5 w-3.5" />
              {isRotating ? 'Rotating...' : 'Update Administrator Password'}
            </button>
          </div>

          {pwdError && (
            <p role="alert" data-testid="password-rotation-error" className="text-xs font-semibold text-[#D32F2F]">
              {pwdError}
            </p>
          )}
          {pwdSuccess && (
            <div
              role="status"
              data-testid="password-rotation-success"
              className="flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 px-3.5 py-2.5 text-xs font-medium text-emerald-800"
            >
              <CheckCircle2 className="h-4 w-4 shrink-0" />
              <span>{pwdSuccess}</span>
            </div>
          )}
        </form>
      </section>
    </div>
  );
}
