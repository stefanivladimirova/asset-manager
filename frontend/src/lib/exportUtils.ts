function triggerDownload(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  a.click()
  URL.revokeObjectURL(url)
}

export function exportJson(filename: string, data: unknown[]) {
  const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' })
  triggerDownload(blob, filename)
}

export function exportCsv(filename: string, headers: string[], rows: (string | number | boolean | null | undefined)[][]) {
  const escape = (cell: string | number | boolean | null | undefined) => {
    if (cell == null) return ''
    return `"${String(cell).replace(/"/g, '""')}"`
  }
  const lines = [headers.join(','), ...rows.map(r => r.map(escape).join(','))]
  const blob = new Blob([lines.join('\n')], { type: 'text/csv' })
  triggerDownload(blob, filename)
}

export function downloadCsvTemplate(filename: string, headers: string[]) {
  exportCsv(filename, headers, [])
}
