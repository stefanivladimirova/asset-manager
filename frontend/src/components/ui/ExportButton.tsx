import { useState, useRef } from 'react'
import { Download, ChevronDown } from 'lucide-react'

interface ExportButtonProps {
  onExportJson: () => void
  onExportCsv: () => void
  disabled?: boolean
  loading?: boolean
}

export function ExportButton({ onExportJson, onExportCsv, disabled, loading }: ExportButtonProps) {
  const [open, setOpen] = useState(false)
  const ref = useRef<HTMLDivElement>(null)

  const handle = (fn: () => void) => {
    fn()
    setOpen(false)
  }

  return (
    <div className="relative" ref={ref} onBlur={e => { if (!ref.current?.contains(e.relatedTarget as Node)) setOpen(false) }}>
      <button
        onClick={() => setOpen(o => !o)}
        disabled={disabled || loading}
        className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] text-xs font-medium text-[var(--color-text-muted)] hover:text-[var(--color-text)] hover:border-[var(--color-primary)]/50 transition-colors disabled:opacity-50"
      >
        <Download size={12} />
        {loading ? 'Loading…' : 'Export'}
        <ChevronDown size={11} className={`transition-transform ${open ? 'rotate-180' : ''}`} />
      </button>
      {open && (
        <div className="absolute right-0 top-full mt-1 z-50 w-36 rounded-lg border border-[var(--color-border)] bg-[var(--color-surface)] shadow-lg overflow-hidden">
          <button
            className="w-full px-3 py-2 text-xs text-left text-[var(--color-text)] hover:bg-[var(--color-surface-2)] transition-colors"
            onClick={() => handle(onExportJson)}
          >
            Export JSON
          </button>
          <button
            className="w-full px-3 py-2 text-xs text-left text-[var(--color-text)] hover:bg-[var(--color-surface-2)] transition-colors"
            onClick={() => handle(onExportCsv)}
          >
            Export CSV
          </button>
        </div>
      )}
    </div>
  )
}
