import { useEffect, useMemo, useState } from 'react';
import { ShieldCheck } from 'lucide-react';
import { AdminLayout } from './components/AdminLayout';
import { PwaStatusBanners } from './components/PwaStatusBanners';
import { ADMIN_NAV_ITEMS } from './config/navigation';
import { AdminAuthProvider, useAdminAuth } from './context/AdminAuthContext';
import { AdminOperationGuardProvider } from './context/AdminOperationGuardContext';
import { ActivityLogsPage } from './pages/ActivityLogsPage';
import { AdminDashboardOverview } from './pages/AdminDashboardOverview';
import { AdminLoginPage } from './pages/AdminLoginPage';
import { AdminSetupPage } from './pages/AdminSetupPage';
import { AnalyticsPage } from './pages/AnalyticsPage';
import { ModeratorManagementPage } from './pages/ModeratorManagementPage';
import { MyPermissionRequestsPage } from './pages/MyPermissionRequestsPage';
import { PermissionRequestsPage } from './pages/PermissionRequestsPage';
import { PropertyApprovalQueuePage } from './pages/PropertyApprovalQueuePage';
import { PropertyReviewPage } from './pages/PropertyReviewPage';
import { ReportedPropertiesPage } from './pages/ReportedPropertiesPage';
import { SettingsPage } from './pages/SettingsPage';
import { UserManagementPage } from './pages/UserManagementPage';
import { VerificationReviewPage } from './pages/VerificationReviewPage';
import type { AdminSectionId, ApprovalStatusFilter } from './types/admin';

const QUEUE_SECTIONS: Record<
  string,
  { heading: string; defaultStatus: ApprovalStatusFilter }
> = {
  approval_verification: {
    heading: 'Property Approval & Verification Queue',
    defaultStatus: 'PENDING_APPROVAL',
  },
  pending_properties: {
    heading: 'Pending Approval Properties',
    defaultStatus: 'PENDING_APPROVAL',
  },
  approved_properties: {
    heading: 'Approved Live Properties',
    defaultStatus: 'APPROVED',
  },
  rejected_properties: {
    heading: 'Rejected Properties',
    defaultStatus: 'REJECTED',
  },
  properties: {
    heading: 'All Property Submissions',
    defaultStatus: 'ALL',
  },
};

const VALID_SHORTCUT_SECTIONS: ReadonlySet<AdminSectionId> = new Set([
  'dashboard',
  'users',
  'moderators',
  'permission_requests',
  'my_permission_requests',
  'properties',
  'approval_verification',
  'live_verifications',
  'pending_properties',
  'approved_properties',
  'rejected_properties',
  'reported_properties',
  'analytics',
  'activity_logs',
  'settings',
]);

function readInitialShortcutSection(): AdminSectionId {
  if (typeof window === 'undefined') return 'dashboard';
  const param = new URLSearchParams(window.location.search).get('section') as AdminSectionId | null;
  if (param && VALID_SHORTCUT_SECTIONS.has(param)) {
    return param;
  }
  return 'dashboard';
}

function AdminPortalRouter() {
  const {
    isBootstrapping,
    isAuthenticated,
    isAdmin,
    isModerator,
    hasPermission,
    setupStatus,
    sessionKey,
  } = useAdminAuth();
  const [activeSection, setActiveSection] = useState<AdminSectionId>(() =>
    readInitialShortcutSection()
  );
  const [queueFilter, setQueueFilter] = useState<{
    status: ApprovalStatusFilter;
    documentStatus: string;
  }>({ status: 'PENDING_APPROVAL', documentStatus: 'ALL' });
  const [reviewPropertyId, setReviewPropertyId] = useState<number | null>(null);
  const [refreshSignal, setRefreshSignal] = useState(0);

  const authorizedSectionIds = useMemo<AdminSectionId[]>(() => {
    return ADMIN_NAV_ITEMS.filter((item) => {
      if (item.adminOnly) return isAdmin;
      if (item.moderatorOnly) return isModerator;
      if (isAdmin) return true;
      if (item.requiredModule) return hasPermission(item.requiredModule, 'READ');
      return false;
    }).map((item) => item.id);
  }, [isAdmin, isModerator, hasPermission]);

  // Reset navigation state when session ends.
  useEffect(() => {
    if (!isAuthenticated) {
      setReviewPropertyId(null);
      setActiveSection(readInitialShortcutSection());
      setQueueFilter({ status: 'PENDING_APPROVAL', documentStatus: 'ALL' });
    }
  }, [isAuthenticated, sessionKey]);

  // Auto-route moderators (or if a permission is dynamically revoked) to their first authorized section.
  useEffect(() => {
    if (!isAuthenticated || authorizedSectionIds.length === 0) return;
    if (!authorizedSectionIds.includes(activeSection)) {
      const preferred =
        isModerator && authorizedSectionIds.includes('live_verifications')
          ? 'live_verifications'
          : authorizedSectionIds[0];
      setActiveSection(preferred);
    }
  }, [isAuthenticated, isModerator, authorizedSectionIds, activeSection]);

  if (isBootstrapping) {
    return (
      <div className="min-h-screen bg-[#F8F9FA] flex flex-col items-center justify-center gap-3 px-4">
        <div className="flex h-12 w-12 items-center justify-center rounded-xl bg-[#D32F2F] text-white animate-pulse">
          <ShieldCheck className="h-6 w-6" aria-hidden="true" />
        </div>
        <p className="text-sm font-semibold text-[#18181B]">
          Connecting to OUTBROKER Admin Security Gateway...
        </p>
      </div>
    );
  }

  if (!isAuthenticated) {
    return (
      <div className="min-h-screen bg-[#F8F9FA]">
        <PwaStatusBanners />
        {setupStatus?.setupRequired ? <AdminSetupPage /> : <AdminLoginPage />}
      </div>
    );
  }

  const handleSelectSection = (section: AdminSectionId) => {
    if (!authorizedSectionIds.includes(section)) {
      return;
    }
    setReviewPropertyId(null);
    setActiveSection(section);
    const preset = QUEUE_SECTIONS[section];
    if (preset) {
      setQueueFilter({ status: preset.defaultStatus, documentStatus: 'ALL' });
    }
  };

  const handleOpenQueueWithFilter = (
    status: ApprovalStatusFilter,
    documentStatus: string = 'ALL'
  ) => {
    setReviewPropertyId(null);
    setQueueFilter({ status, documentStatus });
    if (status === 'PENDING_APPROVAL' && documentStatus === 'ALL') {
      setActiveSection('pending_properties');
    } else if (status === 'APPROVED' && documentStatus === 'ALL') {
      setActiveSection('approved_properties');
    } else if (status === 'REJECTED' && documentStatus === 'ALL') {
      setActiveSection('rejected_properties');
    } else {
      setActiveSection('approval_verification');
    }
  };

  const handleReviewProperty = (propertyId: number) => {
    if (!isAdmin && !hasPermission('PROPERTY_LISTINGS', 'READ')) {
      return;
    }
    setReviewPropertyId(propertyId);
  };

  const handleActionCompleted = () => {
    setRefreshSignal((prev) => prev + 1);
  };

  const queueConfig = QUEUE_SECTIONS[activeSection];

  return (
    <AdminLayout
      key={sessionKey}
      activeSection={activeSection}
      onSelectSection={handleSelectSection}
    >
      {reviewPropertyId !== null ? (
        <PropertyReviewPage
          propertyId={reviewPropertyId}
          onBack={() => setReviewPropertyId(null)}
          onActionCompleted={handleActionCompleted}
        />
      ) : activeSection === 'dashboard' && isAdmin ? (
        <AdminDashboardOverview
          onNavigate={handleSelectSection}
          onOpenQueueWithFilter={handleOpenQueueWithFilter}
          onReviewProperty={handleReviewProperty}
          refreshSignal={refreshSignal}
        />
      ) : activeSection === 'my_permission_requests' ? (
        <MyPermissionRequestsPage refreshSignal={refreshSignal} />
      ) : activeSection === 'moderators' && isAdmin ? (
        <ModeratorManagementPage refreshSignal={refreshSignal} />
      ) : activeSection === 'permission_requests' && isAdmin ? (
        <PermissionRequestsPage refreshSignal={refreshSignal} />
      ) : activeSection === 'live_verifications' ? (
        <VerificationReviewPage
          onOpenPropertyReview={
            isAdmin || hasPermission('PROPERTY_LISTINGS', 'READ')
              ? handleReviewProperty
              : undefined
          }
          onActionCompleted={handleActionCompleted}
          refreshSignal={refreshSignal}
        />
      ) : queueConfig ? (
        <PropertyApprovalQueuePage
          heading={queueConfig.heading}
          initialStatus={queueFilter.status}
          initialDocumentStatus={queueFilter.documentStatus}
          onReviewProperty={handleReviewProperty}
          refreshSignal={refreshSignal}
        />
      ) : activeSection === 'users' && isAdmin ? (
        <UserManagementPage refreshSignal={refreshSignal} />
      ) : activeSection === 'reported_properties' ? (
        <ReportedPropertiesPage
          onReviewProperty={handleReviewProperty}
          refreshSignal={refreshSignal}
        />
      ) : activeSection === 'analytics' ? (
        <AnalyticsPage refreshSignal={refreshSignal} />
      ) : activeSection === 'activity_logs' ? (
        <ActivityLogsPage refreshSignal={refreshSignal} />
      ) : isAdmin ? (
        <SettingsPage refreshSignal={refreshSignal} />
      ) : (
        <MyPermissionRequestsPage refreshSignal={refreshSignal} />
      )}
    </AdminLayout>
  );
}

export function App() {
  return (
    <AdminOperationGuardProvider>
      <AdminAuthProvider>
        <AdminPortalRouter />
      </AdminAuthProvider>
    </AdminOperationGuardProvider>
  );
}

export default App;
