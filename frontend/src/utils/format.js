export const SOURCE_LABELS = {
  FAQ: 'Matched FAQ',
  EXTRACTIVE: 'Extractive answer',
  LLM: 'LLM answer',
  LLM_FALLBACK: 'Extractive fallback',
  NONE: 'No result'
}

export function sourceLabel(source) {
  return SOURCE_LABELS[source] || source || 'Unknown'
}

export function sourceClass(source) {
  return `source-${(source || 'none').toLowerCase()}`
}

export function formatBytes(bytes) {
  const value = Number(bytes || 0)
  if (value < 1024) {
    return `${value} B`
  }
  if (value < 1024 * 1024) {
    return `${(value / 1024).toFixed(1)} KB`
  }
  return `${(value / 1024 / 1024).toFixed(2)} MB`
}

export function formatPercent(rate) {
  return `${(Number(rate || 0) * 100).toFixed(1)}%`
}

export const STATUS_LABELS = {
  UPLOADED: 'Uploaded',
  PARSING: 'Parsing',
  INDEXED: 'Indexed',
  FAILED: 'Failed',
  ACTIVE: 'Active',
  INACTIVE: 'Inactive',
  DISABLED: 'Disabled'
}

export function statusLabel(status) {
  return STATUS_LABELS[status] || status
}

export function statusTagType(status) {
  switch (status) {
    case 'INDEXED':
    case 'ACTIVE':
      return 'success'
    case 'PARSING':
    case 'UPLOADED':
      return 'warning'
    case 'FAILED':
      return 'danger'
    default:
      return 'info'
  }
}
