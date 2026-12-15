import type { Account, Animal, AnimalFilter, NewApplication, NextStep, Page, Session, TotpSetup } from './types'

/** An error answer from the API (its ErrorResponse format), or a network failure (status 0). */
export class ApiError extends Error {
  readonly status: number
  readonly fieldErrors: Record<string, string>
  readonly retryAfterSeconds: number | null

  constructor(status: number, message: string, fieldErrors: Record<string, string> = {}, retryAfterSeconds: number | null = null) {
    super(message)
    this.status = status
    this.fieldErrors = fieldErrors
    this.retryAfterSeconds = retryAfterSeconds
  }
}

const CSRF_COOKIE = '__Host-XSRF-TOKEN'
const CSRF_HEADER = 'X-XSRF-TOKEN'

async function request<T>(method: string, path: string, body?: unknown): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json' }
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json'
  }
  if (method !== 'GET') {
    headers[CSRF_HEADER] = await csrfToken()
  }
  let response: Response
  try {
    // Same origin: the browser sends the session and CSRF cookies by itself.
    response = await fetch(path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) })
  } catch {
    throw new ApiError(0, 'The server could not be reached. Check your connection and try again.')
  }
  if (!response.ok) {
    throw await toApiError(response)
  }
  return response.status === 204 ? (undefined as T) : ((await response.json()) as T)
}

/** The CSRF token is in a cookie that this page can read; the API sets it on GET /api/auth/csrf. */
async function csrfToken(): Promise<string> {
  let token = readCookie(CSRF_COOKIE)
  if (!token) {
    await fetch('/api/auth/csrf')
    token = readCookie(CSRF_COOKIE)
  }
  return token ?? ''
}

function readCookie(name: string): string | null {
  for (const part of document.cookie.split('; ')) {
    const [key, ...value] = part.split('=')
    if (key === name) {
      return decodeURIComponent(value.join('='))
    }
  }
  return null
}

async function toApiError(response: Response): Promise<ApiError> {
  const retryAfter = response.headers.get('Retry-After')
  const retryAfterSeconds = retryAfter !== null && /^\d+$/.test(retryAfter) ? Number(retryAfter) : null
  try {
    const body: unknown = await response.json()
    if (isErrorBody(body)) {
      return new ApiError(response.status, body.message, body.errors ?? {}, retryAfterSeconds)
    }
  } catch {
    // Not JSON: fall through to a generic message.
  }
  return new ApiError(response.status, `Request failed (${response.status}).`, {}, retryAfterSeconds)
}

/** Checked field by field: the body is data from the network, never trusted as-is. */
function isErrorBody(body: unknown): body is { message: string; errors?: Record<string, string> } {
  if (typeof body !== 'object' || body === null || typeof (body as { message?: unknown }).message !== 'string') {
    return false
  }
  const errors = (body as { errors?: unknown }).errors
  return errors === undefined || (typeof errors === 'object' && errors !== null
    && Object.values(errors).every((value) => typeof value === 'string'))
}

const NEXT_STEPS: readonly NextStep[] = ['CHANGE_PASSWORD', 'SET_UP_TOTP', 'ENTER_TOTP_CODE', 'NONE']

function isObject(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

/** Account answers are checked before use, and copied into a fresh object with only the known fields. */
export function toAccount(value: unknown): Account {
  if (!isObject(value) || typeof value.id !== 'number' || typeof value.name !== 'string' || typeof value.email !== 'string'
    || typeof value.mustChangePassword !== 'boolean' || typeof value.totpSetUp !== 'boolean'
    || !NEXT_STEPS.some((step) => step === value.nextStep)) {
    throw new ApiError(0, 'The server sent an answer this page does not understand.')
  }
  return { id: value.id, name: value.name, email: value.email, mustChangePassword: value.mustChangePassword,
    totpSetUp: value.totpSetUp, nextStep: value.nextStep as NextStep }
}

function toTotpSetup(value: unknown): TotpSetup {
  if (!isObject(value) || typeof value.secret !== 'string' || typeof value.otpauthUri !== 'string'
    || !value.otpauthUri.startsWith('otpauth://totp/')) {
    throw new ApiError(0, 'The server sent an answer this page does not understand.')
  }
  return { secret: value.secret, otpauthUri: value.otpauthUri }
}

const optionalString = (value: unknown) => (typeof value === 'string' ? value : null)

function toSessions(value: unknown): Session[] {
  if (!Array.isArray(value)) {
    throw new ApiError(0, 'The server sent an answer this page does not understand.')
  }
  return value.filter((item): item is Record<string, unknown> => isObject(item) && typeof item.id === 'string'
    && typeof item.loggedInAt === 'string' && typeof item.lastActiveAt === 'string')
    .map((item) => ({ id: item.id as string, loggedInAt: item.loggedInAt as string, lastActiveAt: item.lastActiveAt as string,
      clientIp: optionalString(item.clientIp), userAgent: optionalString(item.userAgent), current: item.current === true }))
}

export const api = {
  animals: (page: number, size: number, filter: AnimalFilter = {}) => {
    const query = new URLSearchParams({ page: String(page), size: String(size) })
    for (const [key, value] of Object.entries(filter)) {
      if (value) {
        query.set(key, value)
      }
    }
    return request<Page<Animal>>('GET', `/api/animals?${query}`)
  },
  animal: (id: number) => request<Animal>('GET', `/api/animals/${id}`),
  apply: (animalId: number, application: NewApplication) =>
    request<unknown>('POST', `/api/animals/${animalId}/applications`, application),

  // The associations' area
  me: async () => toAccount(await request<unknown>('GET', '/api/auth/me')),
  login: async (email: string, password: string) => toAccount(await request<unknown>('POST', '/api/auth/login', { email, password })),
  enterCode: (code: string) => request<void>('POST', '/api/auth/totp', { code }),
  startTotpSetup: async () => toTotpSetup(await request<unknown>('POST', '/api/auth/totp/setup')),
  confirmTotpSetup: (code: string) => request<void>('POST', '/api/auth/totp/setup/confirm', { code }),
  changePassword: (currentPassword: string, newPassword: string) =>
    request<void>('POST', '/api/auth/password', { currentPassword, newPassword }),
  sessions: async () => toSessions(await request<unknown>('GET', '/api/auth/sessions')),
  endSession: (id: string, password: string) => request<void>('POST', `/api/auth/sessions/${encodeURIComponent(id)}/end`, { password }),
  endOtherSessions: async (password: string) => {
    const answer = await request<unknown>('POST', '/api/auth/sessions/end-others', { password })
    return isObject(answer) && typeof answer.ended === 'number' ? answer.ended : 0
  },
  logout: () => request<void>('POST', '/api/auth/logout'),
  myAnimalCount: async () => (await request<Page<unknown>>('GET', '/api/me/animals?page=0&size=1')).totalElements,
  myPendingApplicationCount: async () =>
    (await request<Page<unknown>>('GET', '/api/me/applications?status=PENDING&page=0&size=1')).totalElements,
}
