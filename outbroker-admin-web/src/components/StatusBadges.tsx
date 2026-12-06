interface BadgeProps {
  status: string;
}

const PROPERTY_STATUS_STYLES: Record<string, { label: string; classes: string }> = {
  PENDING_APPROVAL: {
    label: 'Pending Approval',
    classes: 'bg-amber-50 text-amber-800 border-amber-200',
  },
  RESUBMITTED: {
    label: 'Resubmitted',
    classes: 'bg-amber-50 text-amber-900 border-amber-300',
  },
  UNDER_REVIEW: {
    label: 'Under Review',
    classes: 'bg-blue-50 text-blue-800 border-blue-200',
  },
  APPROVED: {
    label: 'Approved',
    classes: 'bg-emerald-50 text-emerald-800 border-emerald-200',
  },
  REJECTED: {
    label: 'Rejected',
    classes: 'bg-[#FFEBEE] text-[#B71C1C] border-red-200',
  },
  CHANGES_REQUESTED: {
    label: 'Changes Requested',
    classes: 'bg-orange-50 text-orange-800 border-orange-200',
  },
  SUSPENDED: {
    label: 'Suspended',
    classes: 'bg-rose-50 text-rose-900 border-rose-300',
  },
  DEACTIVATED: {
    label: 'Deactivated',
    classes: 'bg-zinc-100 text-zinc-700 border-zinc-300',
  },
  DELETED: {
    label: 'Archived (Soft-Deleted)',
    classes: 'bg-zinc-200 text-zinc-800 border-zinc-400',
  },
};

const DOCUMENT_STATUS_STYLES: Record<string, { label: string; classes: string }> = {
  NOT_SUBMITTED: {
    label: 'Not Submitted',
    classes: 'bg-zinc-100 text-zinc-700 border-zinc-200',
  },
  PENDING: {
    label: 'Pending Verification',
    classes: 'bg-amber-50 text-amber-800 border-amber-200',
  },
  PENDING_VERIFICATION: {
    label: 'Pending Verification',
    classes: 'bg-amber-50 text-amber-800 border-amber-200',
  },
  VERIFIED: {
    label: 'Verified',
    classes: 'bg-emerald-50 text-emerald-800 border-emerald-200',
  },
  APPROVED: {
    label: 'Verified',
    classes: 'bg-emerald-50 text-emerald-800 border-emerald-200',
  },
  REJECTED: {
    label: 'Rejected',
    classes: 'bg-[#FFEBEE] text-[#B71C1C] border-red-200',
  },
  RESUBMISSION_REQUIRED: {
    label: 'Resubmission Required',
    classes: 'bg-orange-50 text-orange-800 border-orange-200',
  },
};

export function PropertyStatusBadge({ status }: BadgeProps) {
  const key = status.toUpperCase();
  const style = PROPERTY_STATUS_STYLES[key] ?? {
    label: status.replace(/_/g, ' '),
    classes: 'bg-zinc-100 text-zinc-700 border-zinc-200',
  };
  return (
    <span
      className={`inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-semibold whitespace-nowrap ${style.classes}`}
    >
      {style.label}
    </span>
  );
}

export function DocumentStatusBadge({ status }: BadgeProps) {
  const key = status.toUpperCase();
  const style = DOCUMENT_STATUS_STYLES[key] ?? {
    label: status.replace(/_/g, ' '),
    classes: 'bg-zinc-100 text-zinc-700 border-zinc-200',
  };
  return (
    <span
      className={`inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-semibold whitespace-nowrap ${style.classes}`}
    >
      {style.label}
    </span>
  );
}
