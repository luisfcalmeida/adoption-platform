/** "Chrome on Windows" from a User-Agent header; null when it can't tell. Shown as text only. */
export function describeBrowser(userAgent: string | null): string | null {
  if (!userAgent) {
    return null
  }
  const browser = /Edg\//.test(userAgent) ? 'Edge'
    : /OPR\//.test(userAgent) ? 'Opera'
      : /Firefox\//.test(userAgent) ? 'Firefox'
        : /Chrome\//.test(userAgent) ? 'Chrome'
          : /Safari\//.test(userAgent) ? 'Safari'
            : null
  const system = /Windows/.test(userAgent) ? 'Windows'
    : /Android/.test(userAgent) ? 'Android'
      : /iPhone|iPad/.test(userAgent) ? 'iOS'
        : /Mac OS X|Macintosh/.test(userAgent) ? 'macOS'
          : /Linux/.test(userAgent) ? 'Linux'
            : null
  if (browser && system) {
    return `${browser} on ${system}`
  }
  return browser ?? system
}

const DATE_TIME = new Intl.DateTimeFormat('en-GB', { dateStyle: 'medium', timeStyle: 'short' })

/** "12 Dec 2026, 14:03", or null for a value that isn't a date. */
export function formatDateTime(value: string): string | null {
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? null : DATE_TIME.format(date)
}

/** "just now", "5 minutes ago", "3 hours ago", "2 days ago". */
export function timeAgo(value: string, now: Date = new Date()): string | null {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return null
  }
  const minutes = Math.max(0, Math.round((now.getTime() - date.getTime()) / 60000))
  if (minutes < 1) return 'just now'
  if (minutes < 60) return `${minutes} minute${minutes === 1 ? '' : 's'} ago`
  const hours = Math.round(minutes / 60)
  if (hours < 24) return `${hours} hour${hours === 1 ? '' : 's'} ago`
  const days = Math.round(hours / 24)
  return `${days} day${days === 1 ? '' : 's'} ago`
}
