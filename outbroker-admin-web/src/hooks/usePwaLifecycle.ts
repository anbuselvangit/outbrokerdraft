import { useCallback, useEffect, useRef, useState } from 'react';

export interface BeforeInstallPromptEvent extends Event {
  readonly platforms: string[];
  readonly userChoice: Promise<{ outcome: 'accepted' | 'dismissed'; platform: string }>;
  prompt: () => Promise<void>;
}

export interface PwaLifecycleState {
  isOnline: boolean;
  isStandalone: boolean;
  canInstall: boolean;
  updateAvailable: boolean;
  isApplyingUpdate: boolean;
  dismissInstallBanner: () => void;
  triggerInstall: () => Promise<'accepted' | 'dismissed' | 'unavailable'>;
  /**
   * Applies a waiting Service Worker update ONLY if no approval/document/moderation operation is active.
   * Returns `false` and takes zero action when `hasActiveOperation` is true.
   */
  applySafeUpdate: (hasActiveOperation: boolean) => boolean;
}

function detectStandaloneMode(): boolean {
  if (typeof window === 'undefined') return false;
  const mediaMatch =
    typeof window.matchMedia === 'function' &&
    window.matchMedia('(display-mode: standalone)').matches;
  const iosStandalone = Boolean((window.navigator as Navigator & { standalone?: boolean }).standalone);
  return mediaMatch || iosStandalone;
}

/**
 * Manages Service Worker registration, safe update detection (never auto-skipping waiting),
 * Android Chrome install prompt capture, and online/offline awareness.
 */
export function usePwaLifecycle(onReload?: () => void): PwaLifecycleState {
  const [isOnline, setIsOnline] = useState<boolean>(() =>
    typeof navigator !== 'undefined' ? navigator.onLine : true
  );
  const [isStandalone, setIsStandalone] = useState<boolean>(() => detectStandaloneMode());
  const [deferredInstallPrompt, setDeferredInstallPrompt] =
    useState<BeforeInstallPromptEvent | null>(null);
  const [installDismissed, setInstallDismissed] = useState(false);
  const [waitingWorker, setWaitingWorker] = useState<ServiceWorker | null>(null);
  const [isApplyingUpdate, setIsApplyingUpdate] = useState(false);

  const reloadRequestedRef = useRef(false);
  const onReloadRef = useRef(onReload);
  onReloadRef.current = onReload;

  useEffect(() => {
    if (typeof window === 'undefined') return;

    const handleOnline = () => setIsOnline(true);
    const handleOffline = () => setIsOnline(false);

    const handleBeforeInstallPrompt = (event: Event) => {
      event.preventDefault();
      setDeferredInstallPrompt(event as BeforeInstallPromptEvent);
    };

    const handleAppInstalled = () => {
      setDeferredInstallPrompt(null);
      setIsStandalone(true);
    };

    window.addEventListener('online', handleOnline);
    window.addEventListener('offline', handleOffline);
    window.addEventListener('beforeinstallprompt', handleBeforeInstallPrompt);
    window.addEventListener('appinstalled', handleAppInstalled);

    return () => {
      window.removeEventListener('online', handleOnline);
      window.removeEventListener('offline', handleOffline);
      window.removeEventListener('beforeinstallprompt', handleBeforeInstallPrompt);
      window.removeEventListener('appinstalled', handleAppInstalled);
    };
  }, []);

  useEffect(() => {
    if (typeof window === 'undefined' || !('serviceWorker' in navigator)) {
      return;
    }

    let cancelled = false;
    let registrationRef: ServiceWorkerRegistration | null = null;
    let updateIntervalId: ReturnType<typeof setInterval> | null = null;

    const bindRegistration = (registration: ServiceWorkerRegistration) => {
      if (cancelled) return;
      registrationRef = registration;

      if (registration.waiting) {
        setWaitingWorker(registration.waiting);
      }

      const handleUpdateFound = () => {
        const installing = registration.installing;
        if (!installing) return;
        installing.addEventListener('statechange', () => {
          if (
            !cancelled &&
            installing.state === 'installed' &&
            navigator.serviceWorker.controller
          ) {
            setWaitingWorker(registration.waiting ?? installing);
          }
        });
      };

      registration.addEventListener('updatefound', handleUpdateFound);
    };

    const handleControllerChange = () => {
      if (!reloadRequestedRef.current) return;
      reloadRequestedRef.current = false;
      if (onReloadRef.current) {
        onReloadRef.current();
      } else {
        window.location.reload();
      }
    };

    const handleVisibilityChange = () => {
      if (document.visibilityState === 'visible' && registrationRef) {
        void registrationRef.update().catch(() => undefined);
      }
    };

    navigator.serviceWorker.addEventListener('controllerchange', handleControllerChange);
    document.addEventListener('visibilitychange', handleVisibilityChange);

    void navigator.serviceWorker
      .register('/sw.js', { scope: '/' })
      .then((registration) => {
        bindRegistration(registration);
        updateIntervalId = setInterval(() => {
          void registration.update().catch(() => undefined);
        }, 30 * 60 * 1000);
      })
      .catch(() => {
        // Non-fatal in unsupported/local test contexts; app continues normally without SW.
      });

    return () => {
      cancelled = true;
      navigator.serviceWorker.removeEventListener('controllerchange', handleControllerChange);
      document.removeEventListener('visibilitychange', handleVisibilityChange);
      if (updateIntervalId !== null) {
        clearInterval(updateIntervalId);
      }
    };
  }, []);

  const dismissInstallBanner = useCallback(() => {
    setInstallDismissed(true);
  }, []);

  const triggerInstall = useCallback(async (): Promise<'accepted' | 'dismissed' | 'unavailable'> => {
    if (!deferredInstallPrompt) return 'unavailable';
    await deferredInstallPrompt.prompt();
    const result = await deferredInstallPrompt.userChoice;
    if (result.outcome === 'accepted') {
      setDeferredInstallPrompt(null);
    }
    return result.outcome;
  }, [deferredInstallPrompt]);

  const applySafeUpdate = useCallback(
    (hasActiveOperation: boolean): boolean => {
      if (hasActiveOperation || !waitingWorker) {
        return false;
      }
      reloadRequestedRef.current = true;
      setIsApplyingUpdate(true);
      waitingWorker.postMessage({ type: 'SKIP_WAITING' });
      return true;
    },
    [waitingWorker]
  );

  return {
    isOnline,
    isStandalone,
    canInstall: Boolean(deferredInstallPrompt) && !isStandalone && !installDismissed,
    updateAvailable: Boolean(waitingWorker),
    isApplyingUpdate,
    dismissInstallBanner,
    triggerInstall,
    applySafeUpdate,
  };
}
