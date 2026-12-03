import { ArrowLeft, Layers } from 'lucide-react';
import { ADMIN_NAV_ITEMS } from '../config/navigation';
import type { AdminSectionId } from '../types/admin';

interface ModuleScheduledViewProps {
  sectionId: AdminSectionId;
  onReturnToDashboard: () => void;
}

export function ModuleScheduledView({
  sectionId,
  onReturnToDashboard,
}: ModuleScheduledViewProps) {
  const item = ADMIN_NAV_ITEMS.find((nav) => nav.id === sectionId);
  if (!item) return null;

  return (
    <div className="rounded-2xl border border-[#E4E4E7] bg-white p-6 sm:p-8">
      <div className="flex items-start gap-3">
        <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-[#FFEBEE] text-[#D32F2F]">
          <Layers className="h-5 w-5" aria-hidden="true" />
        </div>
        <div>
          <span className="inline-block rounded-full bg-[#FFEBEE] px-2.5 py-0.5 text-xs font-bold text-[#D32F2F]">
            Scheduled for Module {item.moduleNumber}
          </span>
          <h2 className="mt-1.5 text-xl font-bold text-[#18181B]">{item.label}</h2>
          <p className="mt-1 text-sm text-[#52525B]">{item.summary}</p>
        </div>
      </div>

      <div className="mt-6 rounded-xl border border-[#E4E4E7] bg-[#F8F9FA] p-4">
        <h3 className="text-xs font-bold uppercase tracking-wider text-[#52525B]">
          Planned Spring Boot API Integration (ROLE_ADMIN Protected)
        </h3>
        <ul className="mt-2.5 space-y-1.5 font-mono text-xs text-[#18181B]">
          {item.plannedEndpoints.map((ep) => (
            <li key={ep} className="rounded bg-white px-2.5 py-1.5 border border-[#E4E4E7]">
              {ep}
            </li>
          ))}
        </ul>
      </div>

      <button
        type="button"
        onClick={onReturnToDashboard}
        className="mt-6 inline-flex items-center gap-2 rounded-lg border border-[#E4E4E7] bg-white px-4 py-2 text-sm font-semibold text-[#18181B] transition hover:border-[#D32F2F] hover:text-[#D32F2F]"
      >
        <ArrowLeft className="h-4 w-4" aria-hidden="true" />
        Back to Admin Dashboard
      </button>
    </div>
  );
}
