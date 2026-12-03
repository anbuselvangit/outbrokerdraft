import { useRef, useState } from 'react';
import { Eye, EyeOff } from 'lucide-react';

interface PasswordInputProps {
  id: string;
  label: string;
  value: string;
  onChange: (value: string) => void;
  placeholder?: string;
  autoComplete?: string;
  error?: string;
  disabled?: boolean;
  toggleTestId?: string;
}

/**
 * Password input with an integrated right-hand eye icon toggle.
 * Preserves value and cursor selection across visibility toggles and never triggers form submit.
 */
export function PasswordInput({
  id,
  label,
  value,
  onChange,
  placeholder = 'Enter password',
  autoComplete = 'current-password',
  error,
  disabled = false,
  toggleTestId,
}: PasswordInputProps) {
  const [visible, setVisible] = useState(false);
  const inputRef = useRef<HTMLInputElement | null>(null);

  const handleToggleVisibility = () => {
    const inputEl = inputRef.current;
    const selectionStart = inputEl?.selectionStart ?? null;
    const selectionEnd = inputEl?.selectionEnd ?? null;

    setVisible((prev) => !prev);

    requestAnimationFrame(() => {
      if (inputEl && selectionStart !== null && selectionEnd !== null) {
        try {
          inputEl.setSelectionRange(selectionStart, selectionEnd);
        } catch {
          // Ignore browsers that restrict setSelectionRange on unfocused inputs
        }
      }
    });
  };

  return (
    <div className="space-y-1.5">
      <label htmlFor={id} className="block text-sm font-medium text-[#18181B]">
        {label}
      </label>
      <div className="relative">
        <input
          ref={inputRef}
          id={id}
          name={id}
          type={visible ? 'text' : 'password'}
          value={value}
          onChange={(e) => onChange(e.target.value)}
          placeholder={placeholder}
          autoComplete={autoComplete}
          disabled={disabled}
          aria-invalid={Boolean(error)}
          className={`w-full rounded-lg border bg-white px-3.5 py-2.5 pr-11 text-sm text-[#18181B] placeholder:text-[#A1A1AA] transition focus:outline-none focus:ring-2 ${
            error
              ? 'border-[#D32F2F] focus:border-[#D32F2F] focus:ring-[#D32F2F]/20'
              : 'border-[#E4E4E7] focus:border-[#D32F2F] focus:ring-[#D32F2F]/15'
          } disabled:cursor-not-allowed disabled:bg-[#F4F4F5]`}
        />
        <button
          type="button"
          onClick={handleToggleVisibility}
          disabled={disabled}
          data-testid={toggleTestId ?? `${id}-visibility-toggle`}
          aria-label={visible ? 'Hide password' : 'Show password'}
          aria-pressed={visible}
          className="absolute inset-y-0 right-0 flex items-center justify-center px-3 text-[#52525B] transition hover:text-[#D32F2F] focus:outline-none focus-visible:ring-2 focus-visible:ring-[#D32F2F] rounded-r-lg"
        >
          {visible ? (
            <Eye className="h-4 w-4 text-[#D32F2F]" aria-hidden="true" />
          ) : (
            <EyeOff className="h-4 w-4" aria-hidden="true" />
          )}
        </button>
      </div>
      {error && (
        <p role="alert" className="text-xs font-medium text-[#D32F2F]">
          {error}
        </p>
      )}
    </div>
  );
}
