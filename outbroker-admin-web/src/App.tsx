import { useState } from 'react';
import { ShieldCheck } from 'lucide-react';
import { AdminLayout } from './components/AdminLayout';
import { AdminAuthProvider, useAdminAuth } from './context/AdminAuthContext';
import { AdminDashboardOverview } from './pages/AdminDashboardOverview';
import { AdminLoginPage } from './pages/AdminLoginPage';
import { AdminSetupPage } from './pages/AdminSetupPage';
import { ModuleScheduledView } from './pages/ModuleScheduledView';
import type { AdminSectionId } from './types/admin';

function AdminPortalRouter() {
  const { isBootstrapping, isAuthenticated, setupStatus } = useAdminAuth();
  const [activeSection, setActiveSection] = useState<AdminSectionId>('dashboard');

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

  return (
    <AdminLayout activeSection={activeSection} onSelectSection={setActiveSection}>
      {activeSection === 'dashboard' ? (
        <AdminDashboardOverview onNavigate={setActiveSection} />
      ) : (
        <ModuleScheduledView
          sectionId={activeSection}
          onReturnToDashboard={() => setActiveSection('dashboard')}
        />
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
