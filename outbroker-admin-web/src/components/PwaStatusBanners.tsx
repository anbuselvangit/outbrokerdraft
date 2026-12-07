import { Download, RefreshCw, ShieldAlert, WifiOff, X } from 'lucide-react';
import { useAdminOperationGuard } from '../context/AdminOperationGuardContext';
import { usePwaLifecycle } from '../hooks/usePwaLifecycle';

interface PwaStatusBannersProps {
  onReload?: () => void;
}

export function PwaStatusBanners({ onReload }: PwaStatusBannersProps) {
  const { hasActiveOperation, activeLabels } = useAdminOperationGuard();
  const {
    isOnline,
    canInstall,
    updateAvailable,
    isApplyingUpdate,
    dismissInstallBanner,
    triggerInstall,
    applySafeUpdate,
  } = usePwaLifecycle(onReload);

  if (isOnline && !updateAvailable && !canInstall) {
    return null;
  }

  return (
    <div className="space-y-2 px-4 pt-3 lg:px-6" data-testid="pwa-status-banners">
      {!isOnline && (
        <div
          role="alert"
          data-testid="pwa-offline-banner"
          className="flex items-start gap-2.5 rounded-xl border border-amber-300 bg-amber-50 px-3.5 py-2.5 text-xs text-amber-950"
        >
          <WifiOff className="mt-0.5 h-4 w-4 shrink-0 text-amber-700" aria-hidden="true" />
          <div className="min-w-0 flex-1">
            <p className="font-semibold">You are offline</p>
            <p className="mt-0.5 text-amber-900">
              Admin API responses and private documents are never cached offline for security. Reconnect to perform approvals or load live records.
            </p>
          </div>
        </div>
      )}

      {updateAvailable && (
        <div
          role="status"
          data-testid="pwa-update-banner"
          className="flex flex-col gap-2.5 rounded-xl border border-blue-200 bg-blue-50 px-3.5 py-3 text-xs text-blue-950 sm:flex-row sm:items-center sm:justify-between"
        >
          <div className="flex items-start gap-2.5 min-w-0">
            <RefreshCw className="mt-0.5 h-4 w-4 shrink-0 text-blue-700" aria-hidden="true" />
            <div className="min-w-0">
              <p className="font-semibold">A new version of OUTBROKER ADMIN is ready</p>
              {hasActiveOperation ? (
                <p className="mt-0.5 text-blue-900" data-testid="pwa-update-deferred-reason">
                  Update reload is paused while an active operation is open ({activeLabels[0] ?? 'in progress'}). Finish or close it before reloading.
                </p>
              ) : (
                <p className="mt-0.5 text-blue-900">
                  Reload safely to apply the latest console update. You will need to re-verify your in-memory session after reloading.
                </p>
              )}
            </div>
          </div>
          <button
            type="button"
            data-testid="pwa-update-reload-btn"
            disabled={hasActiveOperation || isApplyingUpdate}
            onClick={() => applySafeUpdate(hasActiveOperation)}
            className="inline-flex min-h-[44px] shrink-0 items-center justify-center gap-1.5 rounded-lg bg-[#D32F2F] px-3.5 py-2 text-xs font-semibold text-white transition hover:bg-[#B71C1C] disabled:cursor-not-allowed disabled:opacity-50"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${isApplyingUpdate ? 'animate-spin' : ''}`} aria-hidden="true" />
            {isApplyingUpdate ? 'Updating...' : 'Reload to Update'}
          </button>
        </div>
      )}

      {canInstall && (
        <div
          data-testid="pwa-install-banner"
          className="flex flex-col gap-2.5 rounded-xl border border-[#E4E4E7] bg-white px-3.5 py-3 text-xs text-[#18181B] shadow-2xs sm:flex-row sm:items-center sm:justify-between"
        >
          <div className="flex items-start gap-2.5 min-w-0">
            <ShieldAlert className="mt-0.5 h-4 w-4 shrink-0 text-[#D32F2F]" aria-hidden="true" />
            <div className="min-w-0">
              <p className="font-semibold">Install OUTBROKER ADMIN on this Android device</p>
              <p className="mt-0.5 text-[#52525B]">
                Launch in standalone app mode. Installing does not bypass Cloudflare Access, MFA, or Administrator authentication.
              </p>
            </div>
          </div>
          <div className="flex items-center gap-2 shrink-0">
            <button
              type="button"
              data-testid="pwa-install-btn"
              onClick={() => void triggerInstall()}
              className="inline-flex min-h-[44px] items-center justify-center gap-1.5 rounded-lg bg-[#D32F2F] px-3.5 py-2 text-xs font-semibold text-white transition hover:bg-[#B71C1C]"
            >
              <Download className="h-3.5 w-3.5" aria-hidden="true" />
              Install App
            </button>
            <button
              type="button"
              onClick={dismissInstallBanner}
              aria-label="Dismiss install banner"
              className="inline-flex min-h-[44px] min-w-[44px] items-center justify-center rounded-lg border border-[#E4E4E7] text-[#52525B] hover:bg-[#F4F4F5]"
            >
              <X className="h-4 w-4" aria-hidden="true" />
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
