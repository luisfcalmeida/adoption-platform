import { describe, expect, it } from 'vitest'
import { describeBrowser, formatDateTime, timeAgo } from './sessions'

describe('describeBrowser', () => {
  it('names common browsers and systems', () => {
    expect(describeBrowser('Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/140.0 Safari/537.36 Edg/140.0')).toBe('Edge on Windows')
    expect(describeBrowser('Mozilla/5.0 (Macintosh; Intel Mac OS X 14_5; rv:133.0) Gecko/20100101 Firefox/133.0')).toBe('Firefox on macOS')
    expect(describeBrowser('Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/140.0 Mobile Safari/537.36')).toBe('Chrome on Android')
    expect(describeBrowser('curl/8.10')).toBeNull()
    expect(describeBrowser(null)).toBeNull()
  })
})

describe('timeAgo', () => {
  const now = new Date('2026-12-15T12:00:00Z')
  it('says how long ago', () => {
    expect(timeAgo('2026-12-15T11:59:40Z', now)).toBe('just now')
    expect(timeAgo('2026-12-15T11:59:00Z', now)).toBe('1 minute ago')
    expect(timeAgo('2026-12-15T09:00:00Z', now)).toBe('3 hours ago')
    expect(timeAgo('2026-12-13T12:00:00Z', now)).toBe('2 days ago')
    expect(timeAgo('nonsense', now)).toBeNull()
  })
})

describe('formatDateTime', () => {
  it('returns null for a value that is not a date', () => {
    expect(formatDateTime('nonsense')).toBeNull()
    expect(formatDateTime('2026-12-15T12:00:00Z')).toMatch(/2026/)
  })
})
