import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api, ApiError } from './api'
import { fakeFetch, setCsrfCookie } from './test-data'

describe('api', () => {
  beforeEach(() => {
    setCsrfCookie(null)
  })
  afterEach(() => vi.unstubAllGlobals())

  it('sends the CSRF token from the cookie with a POST', async () => {
    setCsrfCookie('abc123')
    const { fetchFn, calls } = fakeFetch({ status: 201, body: { id: 9 } })
    vi.stubGlobal('fetch', fetchFn)

    await api.apply(2, { applicantName: 'Rita', applicantEmail: 'rita@example.net' })

    expect(calls).toHaveLength(1)
    expect(calls[0]!.url).toBe('/api/animals/2/applications')
    expect((calls[0]!.init!.headers as Record<string, string>)['X-XSRF-TOKEN']).toBe('abc123')
    expect(JSON.parse(calls[0]!.init!.body as string)).toEqual({ applicantName: 'Rita', applicantEmail: 'rita@example.net' })
  })

  it('fetches a CSRF token first when there is none', async () => {
    const { fetchFn, calls } = fakeFetch({ status: 204 }, { status: 201, body: {} })
    vi.stubGlobal('fetch', fetchFn)

    await api.apply(2, { applicantName: 'Rita', applicantEmail: 'rita@example.net' })

    expect(calls.map((call) => call.url)).toEqual(['/api/auth/csrf', '/api/animals/2/applications'])
  })

  it('turns an ErrorResponse into an ApiError with field errors and Retry-After', async () => {
    vi.stubGlobal('fetch', fakeFetch({ status: 429, body: { status: 429, message: 'Too many requests', errors: {} }, headers: { 'Retry-After': '120' } }).fetchFn)

    const error = await api.animals(0, 12).catch((e: unknown) => e)

    expect(error).toBeInstanceOf(ApiError)
    expect(error).toMatchObject({ status: 429, message: 'Too many requests', retryAfterSeconds: 120 })
  })

  it('ignores a malformed error body', async () => {
    vi.stubGlobal('fetch', fakeFetch({ status: 400, body: { message: 'x', errors: { applicantName: { nested: true } } } }).fetchFn)

    const error = await api.animals(0, 12).catch((e: unknown) => e)

    expect(error).toMatchObject({ status: 400, message: 'Request failed (400).', fieldErrors: {} })
  })

  it('reports a network failure as status 0', async () => {
    vi.stubGlobal('fetch', () => Promise.reject(new TypeError('Failed to fetch')))

    await expect(api.animal(1)).rejects.toMatchObject({ status: 0 })
  })
})
