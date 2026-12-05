import { useState, useRef } from 'react'
import { Upload, CheckCircle, XCircle, Download, X } from 'lucide-react'
import { Button } from './Button'
import { downloadCsvTemplate } from '@/lib/exportUtils'
import type { BulkImportResult } from '@/types'

interface ImportModalProps {
  open: boolean
  onClose: () => void
  onImport: (file: File) => Promise<BulkImportResult>
  templateFilename: string
  templateHeaders: string[]
  entityName: string
}

export function ImportModal({ open, onClose, onImport, templateFilename, templateHeaders, entityName }: ImportModalProps) {
  const [file, setFile] = useState<File | null>(null)
  const [dragging, setDragging] = useState(false)
  const [loading, setLoading] = useState(false)
  const [result, setResult] = useState<BulkImportResult | null>(null)
  const [error, setError] = useState<string | null>(null)
  const inputRef = useRef<HTMLInputElement>(null)

  if (!open) return null

  const reset = () => { setFile(null); setResult(null); setError(null) }
  const close = () => { reset(); onClose() }

  const handleFile = (f: File) => { setFile(f); setResult(null); setError(null) }

  const handleDrop = (e: React.DragEvent) => {
    e.preventDefault()
    setDragging(false)
    const f = e.dataTransfer.files[0]
    if (f) handleFile(f)
  }

  const handleSubmit = async () => {
    if (!file) return
    setLoading(true)
    setError(null)
    try {
      const res = await onImport(file)
      setResult(res)
    } catch (e: unknown) {
      const msg = (e as { response?: { data?: { message?: string } } })?.response?.data?.message
      setError(msg ?? 'Import failed')
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50">
      <div className="bg-[var(--color-surface)] rounded-xl border border-[var(--color-border)] shadow-2xl w-full max-w-md mx-4 p-5">
        {/* Header */}
        <div className="flex items-center justify-between mb-4">
          <h2 className="text-sm font-semibold text-[var(--color-text)]">Import {entityName}</h2>
          <button onClick={close} className="text-[var(--color-text-muted)] hover:text-[var(--color-text)]">
            <X size={16} />
          </button>
        </div>

        {!result ? (
          <>
            {/* Drop zone */}
            <div
              className={`border-2 border-dashed rounded-lg p-6 text-center cursor-pointer transition-colors ${
                dragging
                  ? 'border-[var(--color-primary)] bg-[var(--color-primary)]/5'
                  : 'border-[var(--color-border)] hover:border-[var(--color-primary)]/50'
              }`}
              onClick={() => inputRef.current?.click()}
              onDragOver={e => { e.preventDefault(); setDragging(true) }}
              onDragLeave={() => setDragging(false)}
              onDrop={handleDrop}
            >
              <Upload size={24} className="mx-auto mb-2 text-[var(--color-text-muted)]" />
              {file ? (
                <p className="text-sm font-medium text-[var(--color-text)]">{file.name}</p>
              ) : (
                <>
                  <p className="text-sm text-[var(--color-text-muted)]">Drop a file here, or click to browse</p>
                  <p className="text-xs text-[var(--color-text-muted)] mt-1">Accepts .json or .csv</p>
                </>
              )}
              <input
                ref={inputRef}
                type="file"
                accept=".json,.csv"
                className="hidden"
                onChange={e => { const f = e.target.files?.[0]; if (f) handleFile(f) }}
              />
            </div>

            {/* Template download */}
            <button
              onClick={() => downloadCsvTemplate(templateFilename, templateHeaders)}
              className="mt-3 flex items-center gap-1.5 text-xs text-[var(--color-primary)] hover:text-[var(--color-primary-hover)] transition-colors"
            >
              <Download size={11} /> Download CSV template
            </button>

            {/* Format hint */}
            <p className="mt-2 text-xs text-[var(--color-text-muted)]">
              JSON: array of objects with the same field names as the CSV headers.
            </p>

            {error && <p className="mt-2 text-xs text-red-400">{error}</p>}

            <div className="flex gap-2 mt-4">
              <Button size="sm" onClick={handleSubmit} disabled={!file || loading}>
                {loading ? 'Importing…' : 'Import'}
              </Button>
              <Button size="sm" variant="ghost" onClick={close}>Cancel</Button>
            </div>
          </>
        ) : (
          <>
            {/* Result */}
            <div className="space-y-3">
              <div className="flex gap-4 text-sm">
                <div className="flex items-center gap-1.5 text-[var(--color-success)]">
                  <CheckCircle size={14} />
                  <span>{result.created} created</span>
                </div>
                {result.skipped > 0 && (
                  <div className="text-[var(--color-text-muted)] text-xs flex items-center">{result.skipped} skipped</div>
                )}
                {result.errors.length > 0 && (
                  <div className="flex items-center gap-1.5 text-red-400">
                    <XCircle size={14} />
                    <span>{result.errors.length} error{result.errors.length > 1 ? 's' : ''}</span>
                  </div>
                )}
              </div>

              {result.errors.length > 0 && (
                <div className="max-h-40 overflow-y-auto rounded-lg border border-[var(--color-border)] divide-y divide-[var(--color-border)]/50">
                  {result.errors.map((e, i) => (
                    <div key={i} className="px-3 py-2 text-xs">
                      <span className="font-medium text-[var(--color-text-muted)]">Row {e.row}:</span>{' '}
                      <span className="text-red-400">{e.message}</span>
                    </div>
                  ))}
                </div>
              )}
            </div>

            <div className="flex gap-2 mt-4">
              <Button size="sm" variant="secondary" onClick={reset}>Import another file</Button>
              <Button size="sm" variant="ghost" onClick={close}>Close</Button>
            </div>
          </>
        )}
      </div>
    </div>
  )
}
