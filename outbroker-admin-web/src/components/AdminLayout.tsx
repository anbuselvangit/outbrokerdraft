import React, { useMemo, useState } from 'react';
import {
  Activity,
  BarChart3,
  Building2,
  Camera,
  CheckCircle2,
  Clock,
  FileCheck2,
  Flag,
  Inbox,
  KeyRound,
  LayoutDashboard,
  LogOut,
  Menu,
  MoreHorizontal,
  Settings,
  ShieldCheck,
  UserCog,
  Users,
  X,
  XCircle,
} from 'lucide-react';
import { ADMIN_NAV_ITEMS, NAV_GROUPS, type AdminNavItem } from '../config/navigation';
import { useAdminAuth } from '../context/AdminAuthContext';
import type { AdminSectionId } from '../types/admin';
import { PwaStatusBanners } from './PwaStatusBanners';

const SECTION_ICONS: Record<AdminSectionId, React.ComponentType<{ className?: string }>> = {
  dashboard: LayoutDashboard,
  users: Users,
  moderators: UserCog,
  permission_requests: Inbox,
  my_permission_requests: KeyRound,
  properties: Building2,
  approval_verification: FileCheck2,
  live_verifications: Camera,
  pending_properties: Clock,
  approved_properties: CheckCircle2,
  rejected_properties: XCircle,
  reported_properties: Flag,
  analytics: BarChart3,
  activity_logs: Activity,
  settings: Settings,
};

const QUEUE_SECTION_IDS: ReadonlySet<AdminSectionId> = new Set([
  'approval_verification',
  'live_verifications',
  'pending_properties',
  'approved_properties',
  'rejected_properties',
  'properties',
]);

interface AdminLayoutProps {
  activeSection: AdminSectionId;
  onSelectSection: (section: AdminSectionId) => void;
  children: React.ReactNode;
}

export function AdminLayout({ activeSection, onSelectSection, children }: AdminLayoutProps) {
  const { admin, isAdmin, isModerator, hasPermission, backendHealth, logout } = useAdminAuth();
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [showLogoutConfirm, setShowLogoutConfirm] = useState(false);
  const [isLoggingOut, setIsLoggingOut] = useState(false);

  const visibleNavItems = useMemo(() => {
    return ADMIN_NAV_ITEMS.filter((item) => {
      if (item.adminOnly) return isAdmin;
      if (item.moderatorOnly) return isModerator;
      if (isAdmin) return true;
      if (item.requiredModule) {
        return hasPermission(item.requiredModule, 'READ');
      }
      return false;
    });
  }, [isAdmin, isModerator, hasPermission]);

  const currentNav =
    visibleNavItems.find((item) => item.id === activeSection) ??
    ADMIN_NAV_ITEMS.find((item) => item.id === activeSection) ??
    visibleNavItems[0] ??
    ADMIN_NAV_ITEMS[0];

  const handleNavClick = (id: AdminSectionId) => {
    onSelectSection(id);
    setMobileMenuOpen(false);
  };

  const handleConfirmLogout = async () => {
    setIsLoggingOut(true);
    try {
      await logout();
    } finally {
      setIsLoggingOut(false);
      setShowLogoutConfirm(false);
    }
  };

  const isQueueActive = QUEUE_SECTION_IDS.has(activeSection);
  const isMoreSectionActive =
    activeSection === 'users' ||
    activeSection === 'moderators' ||
    activeSection === 'permission_requests' ||
    activeSection === 'analytics' ||
    activeSection === 'activity_logs';

  const portalLabel = isAdmin ? 'OUTBROKER ADMIN' : 'OUTBROKER MODERATOR';
  const roleBadgeLabel = isAdmin ? 'ADMIN' : 'MODERATOR';

  const renderSidebarContent = () => (
    <div className="flex h-full flex-col bg-white safe-area-pt safe-area-pb">
      {/* Sidebar Brand */}
      <div className="flex h-16 items-center justify-between border-b border-[#E4E4E7] px-5">
        <div className="flex items-center gap-2.5">
          <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-[#D32F2F] text-white">
            <ShieldCheck className="h-4.5 w-4.5" aria-hidden="true" />
          </div>
          <div className="leading-tight">
            <div className="font-display text-base font-extrabold tracking-tight text-[#18181B]">
              OUT<span className="text-[#D32F2F]">BROKER</span>
            </div>
            <div className="text-[10px] font-bold uppercase tracking-wider text-[#D32F2F]">
              {portalLabel}
            </div>
          </div>
        </div>
        <button
          type="button"
          onClick={() => setMobileMenuOpen(false)}
          aria-label="Close navigation menu"
          className="inline-flex min-h-[44px] min-w-[44px] items-center justify-center rounded-lg text-[#52525B] hover:bg-[#F4F4F5] lg:hidden"
        >
          <X className="h-5 w-5" />
        </button>
      </div>

      {/* Grouped Dynamic Navigation Items */}
      <nav aria-label="Admin sections" className="flex-1 overflow-y-auto px-3 py-4 space-y-5">
        {NAV_GROUPS.map((group) => {
          const items = visibleNavItems.filter((item) => item.group === group);
          if (items.length === 0) return null;
          return (
            <div key={group}>
              <p className="mb-1.5 px-2.5 text-[11px] font-semibold uppercase tracking-wider text-[#71717A]">
                {group}
              </p>
              <ul className="space-y-0.5">
                {items.map((item: AdminNavItem) => {
                  const Icon = SECTION_ICONS[item.id];
                  const isActive = activeSection === item.id;
                  return (
                    <li key={item.id}>
                      <button
                        type="button"
                        onClick={() => handleNavClick(item.id)}
                        data-testid={`nav-${item.id}`}
                        aria-current={isActive ? 'page' : undefined}
                        className={`flex min-h-[44px] w-full items-center justify-between rounded-lg px-2.5 py-2 text-left text-sm font-medium transition ${
                          isActive
                            ? 'bg-[#FFEBEE] text-[#D32F2F]'
                            : 'text-[#3F3F46] hover:bg-[#F4F4F5] hover:text-[#18181B]'
                        }`}
                      >
                        <span className="flex items-center gap-2.5 min-w-0">
                          <Icon
                            className={`h-4 w-4 shrink-0 ${
                              isActive ? 'text-[#D32F2F]' : 'text-[#71717A]'
                            }`}
                          />
                          <span className="truncate">{item.label}</span>
                        </span>
                        {item.moduleNumber > 1 && (
                          <span className="ml-2 shrink-0 rounded bg-[#F4F4F5] px-1.5 py-0.5 text-[10px] font-semibold text-[#71717A]">
                            M{item.moduleNumber}
                          </span>
                        )}
                      </button>
                    </li>
                  );
                })}
              </ul>
            </div>
          );
        })}
      </nav>

      {/* Bottom Portal Identity */}
      <div className="border-t border-[#E4E4E7] p-3">
        <div className="rounded-xl bg-[#F8F9FA] p-3">
          <div className="flex items-center justify-between gap-2">
            <div className="min-w-0">
              <p className="truncate text-sm font-semibold text-[#18181B]">
                {admin?.fullName ?? (isAdmin ? 'Administrator' : 'Moderator')}
              </p>
              <p className="truncate text-xs text-[#52525B]">{admin?.email ?? ''}</p>
            </div>
            <span
              data-testid="sidebar-role-badge"
              className={`shrink-0 rounded-full px-2 py-0.5 text-[10px] font-bold uppercase text-white ${
                isAdmin ? 'bg-[#D32F2F]' : 'bg-[#18181B]'
              }`}
            >
              {roleBadgeLabel}
            </span>
          </div>
          <button
            type="button"
            onClick={() => setShowLogoutConfirm(true)}
            data-testid="sidebar-logout-button"
            className="mt-3 inline-flex min-h-[40px] w-full items-center justify-center gap-2 rounded-lg border border-[#E4E4E7] bg-white px-3 py-1.5 text-xs font-semibold text-[#18181B] transition hover:border-[#D32F2F] hover:text-[#D32F2F]"
          >
            <LogOut className="h-3.5 w-3.5" aria-hidden="true" />
            Sign Out
          </button>
        </div>
      </div>
    </div>
  );

  return (
    <div className="min-h-screen bg-[#F8F9FA] flex">
      {/* Desktop Fixed Sidebar */}
      <aside className="hidden lg:flex lg:w-[264px] lg:shrink-0 lg:flex-col lg:border-r lg:border-[#E4E4E7]">
        {renderSidebarContent()}
      </aside>

      {/* Mobile Slide-Over Drawer */}
      {mobileMenuOpen && (
        <div
          className="fixed inset-0 z-40 flex lg:hidden"
          role="dialog"
          aria-modal="true"
          aria-label="Authorized portal modules"
          data-testid="mobile-nav-drawer"
        >
          <div
            className="fixed inset-0 bg-black/45"
            onClick={() => setMobileMenuOpen(false)}
          />
          <div className="relative z-50 flex w-72 max-w-[85vw] flex-col shadow-xl">
            {renderSidebarContent()}
          </div>
        </div>
      )}

      {/* Main Content Area */}
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-20 flex h-16 items-center justify-between border-b border-[#E4E4E7] bg-white px-4 sm:px-6 safe-area-pt">
          <div className="flex items-center gap-2.5 min-w-0">
            <button
              type="button"
              onClick={() => setMobileMenuOpen(true)}
              aria-label="Open navigation menu"
              data-testid="mobile-menu-button"
              className="inline-flex min-h-[44px] min-w-[44px] items-center justify-center rounded-lg text-[#52525B] hover:bg-[#F4F4F5] lg:hidden"
            >
              <Menu className="h-5 w-5" />
            </button>
            <div className="min-w-0">
              <p className="text-[10px] font-bold uppercase tracking-wider text-[#D32F2F] lg:hidden">
                {portalLabel}
              </p>
              <h1 className="truncate text-base font-bold text-[#18181B] sm:text-lg">
                {currentNav.label}
              </h1>
            </div>
          </div>

          <div className="flex items-center gap-2.5 sm:gap-3">
            <span
              className={`hidden sm:inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-xs font-medium ${
                backendHealth
                  ? 'bg-emerald-50 text-emerald-700 border border-emerald-200'
                  : 'bg-amber-50 text-amber-800 border border-amber-200'
              }`}
            >
              <span
                className={`h-2 w-2 rounded-full ${
                  backendHealth ? 'bg-emerald-500' : 'bg-amber-500'
                }`}
              />
              {backendHealth ? 'Spring Boot Connected' : 'API Status Unverified'}
            </span>
            <button
              type="button"
              onClick={() => setShowLogoutConfirm(true)}
              data-testid="topbar-logout-button"
              className="inline-flex min-h-[40px] items-center gap-1.5 rounded-lg border border-[#E4E4E7] bg-white px-3 py-1.5 text-xs font-semibold text-[#18181B] transition hover:border-[#D32F2F] hover:text-[#D32F2F]"
            >
              <LogOut className="h-3.5 w-3.5" aria-hidden="true" />
              Sign Out
            </button>
          </div>
        </header>

        {/* PWA Offline, Safe Update & Android Install Banners */}
        <PwaStatusBanners />

        <main className="mx-auto w-full max-w-7xl flex-1 p-4 pb-24 sm:p-6 lg:pb-6">{children}</main>
      </div>

      {/* Fixed Mobile Bottom Navigation Bar (< 1024px) */}
      <nav
        aria-label="Mobile primary navigation"
        data-testid="mobile-bottom-nav"
        className="fixed inset-x-0 bottom-0 z-30 border-t border-[#E4E4E7] bg-white/95 backdrop-blur-sm safe-area-pb lg:hidden"
      >
        {isAdmin ? (
          <div className="grid grid-cols-5">
            <button
              type="button"
              onClick={() => handleNavClick('dashboard')}
              data-testid="bottom-nav-dashboard"
              aria-current={activeSection === 'dashboard' ? 'page' : undefined}
              className={`flex min-h-[56px] flex-col items-center justify-center gap-0.5 px-1 py-1.5 text-[11px] font-semibold transition ${
                activeSection === 'dashboard'
                  ? 'text-[#D32F2F]'
                  : 'text-[#52525B] hover:text-[#18181B]'
              }`}
            >
              <LayoutDashboard className="h-5 w-5" aria-hidden="true" />
              <span>Overview</span>
            </button>

            <button
              type="button"
              onClick={() => handleNavClick('approval_verification')}
              data-testid="bottom-nav-queue"
              aria-current={isQueueActive ? 'page' : undefined}
              className={`flex min-h-[56px] flex-col items-center justify-center gap-0.5 px-1 py-1.5 text-[11px] font-semibold transition ${
                isQueueActive ? 'text-[#D32F2F]' : 'text-[#52525B] hover:text-[#18181B]'
              }`}
            >
              <FileCheck2 className="h-5 w-5" aria-hidden="true" />
              <span>Queue</span>
            </button>

            <button
              type="button"
              onClick={() => handleNavClick('reported_properties')}
              data-testid="bottom-nav-reports"
              aria-current={activeSection === 'reported_properties' ? 'page' : undefined}
              className={`flex min-h-[56px] flex-col items-center justify-center gap-0.5 px-1 py-1.5 text-[11px] font-semibold transition ${
                activeSection === 'reported_properties'
                  ? 'text-[#D32F2F]'
                  : 'text-[#52525B] hover:text-[#18181B]'
              }`}
            >
              <Flag className="h-5 w-5" aria-hidden="true" />
              <span>Reports</span>
            </button>

            <button
              type="button"
              onClick={() => handleNavClick('settings')}
              data-testid="bottom-nav-settings"
              aria-current={activeSection === 'settings' ? 'page' : undefined}
              className={`flex min-h-[56px] flex-col items-center justify-center gap-0.5 px-1 py-1.5 text-[11px] font-semibold transition ${
                activeSection === 'settings'
                  ? 'text-[#D32F2F]'
                  : 'text-[#52525B] hover:text-[#18181B]'
              }`}
            >
              <Settings className="h-5 w-5" aria-hidden="true" />
              <span>Settings</span>
            </button>

            <button
              type="button"
              onClick={() => setMobileMenuOpen(true)}
              data-testid="bottom-nav-more"
              aria-expanded={mobileMenuOpen}
              className={`flex min-h-[56px] flex-col items-center justify-center gap-0.5 px-1 py-1.5 text-[11px] font-semibold transition ${
                mobileMenuOpen || isMoreSectionActive
                  ? 'text-[#D32F2F]'
                  : 'text-[#52525B] hover:text-[#18181B]'
              }`}
            >
              <MoreHorizontal className="h-5 w-5" aria-hidden="true" />
              <span>More</span>
            </button>
          </div>
        ) : (
          <div className="grid grid-cols-3">
            <button
              type="button"
              onClick={() => handleNavClick('my_permission_requests')}
              data-testid="bottom-nav-my-requests"
              aria-current={activeSection === 'my_permission_requests' ? 'page' : undefined}
              className={`flex min-h-[56px] flex-col items-center justify-center gap-0.5 px-1 py-1.5 text-[11px] font-semibold transition ${
                activeSection === 'my_permission_requests'
                  ? 'text-[#D32F2F]'
                  : 'text-[#52525B] hover:text-[#18181B]'
              }`}
            >
              <KeyRound className="h-5 w-5" aria-hidden="true" />
              <span>Permissions</span>
            </button>

            {hasPermission('VERIFICATION_REVIEW', 'READ') ? (
              <button
                type="button"
                onClick={() => handleNavClick('live_verifications')}
                data-testid="bottom-nav-verifications"
                aria-current={activeSection === 'live_verifications' ? 'page' : undefined}
                className={`flex min-h-[56px] flex-col items-center justify-center gap-0.5 px-1 py-1.5 text-[11px] font-semibold transition ${
                  activeSection === 'live_verifications'
                    ? 'text-[#D32F2F]'
                    : 'text-[#52525B] hover:text-[#18181B]'
                }`}
              >
                <Camera className="h-5 w-5" aria-hidden="true" />
                <span>Verify</span>
              </button>
            ) : (
              <div />
            )}

            <button
              type="button"
              onClick={() => setMobileMenuOpen(true)}
              data-testid="bottom-nav-more"
              aria-expanded={mobileMenuOpen}
              className={`flex min-h-[56px] flex-col items-center justify-center gap-0.5 px-1 py-1.5 text-[11px] font-semibold transition ${
                mobileMenuOpen ? 'text-[#D32F2F]' : 'text-[#52525B] hover:text-[#18181B]'
              }`}
            >
              <MoreHorizontal className="h-5 w-5" aria-hidden="true" />
              <span>Modules</span>
            </button>
          </div>
        )}
      </nav>

      {/* Sign Out Confirmation Modal */}
      {showLogoutConfirm && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/45 p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="logout-modal-title"
        >
          <div className="max-h-[90vh] w-full max-w-sm overflow-y-auto rounded-2xl border border-[#E4E4E7] bg-white p-6 shadow-xl">
            <h2 id="logout-modal-title" className="text-lg font-bold text-[#18181B]">
              Sign Out of {isAdmin ? 'Admin Console' : 'Moderator Portal'}?
            </h2>
            <p className="mt-2 text-sm text-[#52525B]">
              Your in-memory access token will be cleared and your active refresh token will be revoked on the Spring Boot backend.
            </p>
            <div className="mt-5 flex items-center justify-end gap-2.5">
              <button
                type="button"
                onClick={() => setShowLogoutConfirm(false)}
                disabled={isLoggingOut}
                className="min-h-[44px] rounded-lg border border-[#E4E4E7] px-4 py-2 text-sm font-semibold text-[#3F3F46] hover:bg-[#F4F4F5]"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={handleConfirmLogout}
                disabled={isLoggingOut}
                data-testid="confirm-logout-button"
                className="min-h-[44px] rounded-lg bg-[#D32F2F] px-4 py-2 text-sm font-semibold text-white hover:bg-[#B71C1C] disabled:opacity-60"
              >
                {isLoggingOut ? 'Signing Out...' : 'Confirm Sign Out'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
