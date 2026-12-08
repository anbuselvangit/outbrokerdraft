import React, { createContext, useCallback, useContext, useEffect, useId, useMemo, useState } from 'react';

interface AdminOperationGuardContextValue {
  hasActiveOperation: boolean;
  activeLabels: string[];
  registerOperation: (id: string, label: string) => void;
  unregisterOperation: (id: string) => void;
}

const AdminOperationGuardContext = createContext<AdminOperationGuardContextValue | null>(null);

/**
 * Tracks active administrator mutations and open decision modals so a waiting PWA
 * Service Worker update can never silently reload the console mid-approval.
 */
export function AdminOperationGuardProvider({ children }: { children: React.ReactNode }) {
  const [operations, setOperations] = useState<Record<string, string>>({});

  const registerOperation = useCallback((id: string, label: string) => {
    setOperations((prev) => {
      if (prev[id] === label) return prev;
      return { ...prev, [id]: label };
    });
  }, []);

  const unregisterOperation = useCallback((id: string) => {
    setOperations((prev) => {
      if (!(id in prev)) return prev;
      const next = { ...prev };
      delete next[id];
      return next;
    });
  }, []);

  const value = useMemo<AdminOperationGuardContextValue>(() => {
    const activeLabels = Object.values(operations);
    return {
      hasActiveOperation: activeLabels.length > 0,
      activeLabels,
      registerOperation,
      unregisterOperation,
    };
  }, [operations, registerOperation, unregisterOperation]);

  return (
    <AdminOperationGuardContext.Provider value={value}>
      {children}
    </AdminOperationGuardContext.Provider>
  );
}

export function useAdminOperationGuard(): AdminOperationGuardContextValue {
  const ctx = useContext(AdminOperationGuardContext);
  if (!ctx) {
    throw new Error('useAdminOperationGuard must be used inside AdminOperationGuardProvider.');
  }
  return ctx;
}

/**
 * Declarative hook for pages/modals to mark an approval, verification, moderation,
 * or settings operation as active so PWA update reloads are safely deferred.
 */
export function useActiveOperationGuard(isActive: boolean, label: string): void {
  const id = useId();
  const ctx = useContext(AdminOperationGuardContext);
  const registerOperation = ctx?.registerOperation;
  const unregisterOperation = ctx?.unregisterOperation;

  useEffect(() => {
    if (!registerOperation || !unregisterOperation) return;
    if (isActive) {
      registerOperation(id, label);
    } else {
      unregisterOperation(id);
    }
    return () => {
      unregisterOperation(id);
    };
  }, [registerOperation, unregisterOperation, id, isActive, label]);
}
