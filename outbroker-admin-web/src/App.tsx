import { useState } from 'react';
import { ShieldCheck } from 'lucide-react';
import { AdminLayout } from './components/AdminLayout';
import { AdminAuthProvider, useAdminAuth } from './context/AdminAuthContext';
import { ActivityLogsPage } from './pages/ActivityLogsPage';
import { AdminDashboardOverview } from './pages/AdminDashboardOverview';
import { AdminLoginPage } from './pages/AdminLoginPage';
import { AdminSetupPage } from './pages/AdminSetupPage';
import { AnalyticsPage } from './pages/AnalyticsPage';
import { PropertyApprovalQueuePage } from './pages/PropertyApprovalQueuePage';
import { PropertyReviewPage } from './pages/PropertyReviewPage';
import { ReportedPropertiesPage } from './pages/ReportedPropertiesPage';
import { SettingsPage } from './pages/SettingsPage';
import { UserManagementPage } from './pages/UserManagementPage';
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

function AdminPortalRouter() {
  const { isBootstrapping, isAuthenticated, setupStatus } = useAdminAuth();
  const [activeSection, setActiveSection] = useState<AdminSectionId>('dashboard');
  const [queueFilter, setQueueFilter] = useState<{
    status: ApprovalStatusFilter;
    documentStatus: string;
  }>({ status: 'PENDING_APPROVAL', documentStatus: 'ALL' });
  const [reviewPropertyId, setReviewPropertyId] = useState<number | null>(null);
  const [refreshSignal, setRefreshSignal] = useState(0);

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
    if (setupStatus?.setupRequired) {
      return <AdminSetupPage />;
    }
    return <AdminLoginPage />;
  }

  const handleSelectSection = (section: AdminSectionId) => {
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
    setReviewPropertyId(propertyId);
  };

  const handleActionCompleted = () => {
    setRefreshSignal((prev) => prev + 1);
  };

  const queueConfig = QUEUE_SECTIONS[activeSection];

  return (
    <AdminLayout activeSection={activeSection} onSelectSection={handleSelectSection}>
      {reviewPropertyId !== null ? (
        <PropertyReviewPage
          propertyId={reviewPropertyId}
          onBack={() => setReviewPropertyId(null)}
          onActionCompleted={handleActionCompleted}
        />
      ) : activeSection === 'dashboard' ? (
        <AdminDashboardOverview
          onNavigate={handleSelectSection}
          onOpenQueueWithFilter={handleOpenQueueWithFilter}
          onReviewProperty={handleReviewProperty}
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
      ) : activeSection === 'users' ? (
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
      ) : (
        <SettingsPage refreshSignal={refreshSignal} />
      )}
    </AdminLayout>
  );
}

export function App() {
  return (
    <AdminAuthProvider>
      <AdminPortalRouter />
    </AdminAuthProvider>
  );
}

export default App;
