import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { routes } from '../App'
import { setCsrfCookie } from '../test-data'
import { toAccount } from '../api'
import type { Account } from '../types'

type Answer = { status: number; body?: unknown }

/**
 * A fetch stand-in that answers by "METHOD /path" (query left out). A handler that's a list answers with its
 * items in turn and then keeps answering with the last one.
 */
function apiFake(handlers: Record<string, Answer | Answer[]>) {
  const calls: Array<{ key: string; body: unknown }> = []
  const fetchFn = async (url: string, init?: RequestInit) => {
    const key = `${init?.method ?? 'GET'} ${url.split('?')[0]}`
    calls.push({ key, body: init?.body ? JSON.parse(init.body as string) : undefined })
    const handler = handlers[key]
    const answer: Answer = (Array.isArray(handler) ? (handler.length > 1 ? handler.shift() : handler[0]) : handler) ?? { status: 404 }
    return new Response(answer.body === undefined ? null : JSON.stringify(answer.body),
      { status: answer.status, headers: { 'Content-Type': 'application/json' } })
  }
  return { fetchFn, calls }
}

const account = (nextStep: Account['nextStep'], overrides: Partial<Account> = {}): Account => ({
  id: 1, name: 'Happy Paws', email: 'info@happypaws.example', mustChangePassword: nextStep === 'CHANGE_PASSWORD',
  totpSetUp: nextStep !== 'CHANGE_PASSWORD' && nextStep !== 'SET_UP_TOTP', nextStep, ...overrides,
})

const counts = {
  'GET /api/me/animals': { status: 200, body: { content: [], totalElements: 4, totalPages: 4, number: 0, size: 1 } },
  'GET /api/me/applications': { status: 200, body: { content: [], totalElements: 2, totalPages: 2, number: 0, size: 1 } },
}

function renderAt(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  render(<RouterProvider router={router} />)
  return router
}

describe('the associations area', () => {
  beforeEach(() => setCsrfCookie('token'))
  afterEach(() => {
    vi.unstubAllGlobals()
    localStorage.clear()
    sessionStorage.clear()
  })

  it('sends a visitor without a session to the sign-in page', async () => {
    vi.stubGlobal('fetch', apiFake({ 'GET /api/auth/me': { status: 401 } }).fetchFn)

    const router = renderAt('/association/account')

    expect(await screen.findByRole('heading', { name: 'Log in' })).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/association/sign-in')
  })

  it('logs in with the password and the code, and keeps nothing in browser storage', async () => {
    const fake = apiFake({
      'GET /api/auth/me': [{ status: 401 }, { status: 200, body: account('NONE') }],
      'POST /api/auth/login': { status: 200, body: account('ENTER_TOTP_CODE') },
      'POST /api/auth/totp': { status: 204 },
      ...counts,
    })
    vi.stubGlobal('fetch', fake.fetchFn)
    const user = userEvent.setup()

    renderAt('/association')
    await user.type(await screen.findByLabelText('Email'), 'info@happypaws.example')
    await user.type(screen.getByLabelText('Password'), 'a long passphrase here')
    await user.click(screen.getByRole('button', { name: 'Continue' }))
    const code = await screen.findByLabelText('6-digit code')
    expect(code).toHaveAttribute('autocomplete', 'one-time-code')
    expect(code).toHaveAttribute('inputmode', 'numeric')
    await user.type(code, '12a3456')
    await user.click(screen.getByRole('button', { name: 'Log in' }))

    expect(await screen.findByRole('heading', { name: 'Happy Paws', level: 1 })).toBeInTheDocument()
    expect(await screen.findByText('4')).toBeInTheDocument()
    expect(fake.calls.find((call) => call.key === 'POST /api/auth/totp')?.body).toEqual({ code: '123456' })
    expect(screen.getByRole('button', { name: 'Log out' })).toBeInTheDocument()
    expect(localStorage.length + sessionStorage.length).toBe(0)
  })

  it('says when the email or password is wrong', async () => {
    vi.stubGlobal('fetch', apiFake({
      'GET /api/auth/me': { status: 401 },
      'POST /api/auth/login': { status: 401, body: { message: 'Unauthorized' } },
    }).fetchFn)
    const user = userEvent.setup()

    renderAt('/association/sign-in')
    await user.type(await screen.findByLabelText('Email'), 'info@happypaws.example')
    await user.type(screen.getByLabelText('Password'), 'wrong')
    await user.click(screen.getByRole('button', { name: 'Continue' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Wrong email or password.')
  })

  it('lets the password be shown, pasted and filled in by a password manager', async () => {
    vi.stubGlobal('fetch', apiFake({ 'GET /api/auth/me': { status: 401 } }).fetchFn)
    const user = userEvent.setup()

    renderAt('/association/sign-in')
    const password = await screen.findByLabelText('Password')
    expect(password).toHaveAttribute('type', 'password')
    expect(password).toHaveAttribute('autocomplete', 'current-password')
    password.focus()
    await user.paste('pasted passphrase')
    expect(password).toHaveValue('pasted passphrase')
    await user.click(screen.getByRole('button', { name: 'Show password' }))
    expect(password).toHaveAttribute('type', 'text')
    expect(screen.getByRole('button', { name: 'Hide password' })).toBeInTheDocument()
  })

  it("asks for a new password after the first login, without asking for the operator's password again", async () => {
    const fake = apiFake({
      'GET /api/auth/me': [{ status: 401 }, { status: 200, body: account('SET_UP_TOTP') }],
      'POST /api/auth/login': { status: 200, body: account('CHANGE_PASSWORD') },
      'POST /api/auth/password': { status: 204 },
    })
    vi.stubGlobal('fetch', fake.fetchFn)
    const user = userEvent.setup()

    renderAt('/association/sign-in')
    await user.type(await screen.findByLabelText('Email'), 'info@happypaws.example')
    await user.type(screen.getByLabelText('Password'), 'operator initial pw')
    await user.click(screen.getByRole('button', { name: 'Continue' }))
    await screen.findByRole('heading', { name: 'Choose your password' })
    expect(screen.queryByLabelText('Password from the operator')).not.toBeInTheDocument()
    await user.type(screen.getByLabelText('New password'), 'four unrelated words here')
    await user.type(screen.getByLabelText('Repeat the new password'), 'four unrelated words here')
    await user.click(screen.getByRole('button', { name: 'Save and continue' }))

    expect(await screen.findByRole('heading', { name: 'Add your phone' })).toBeInTheDocument()
    expect(fake.calls.find((call) => call.key === 'POST /api/auth/password')?.body)
      .toEqual({ currentPassword: 'operator initial pw', newPassword: 'four unrelated words here' })
    const steps = within(screen.getByRole('list', { name: 'Steps' })).getAllByRole('listitem').map((item) => item.textContent)
    expect(steps).toEqual(['Password', 'New password', '3Authenticator', '4Code'])
  })

  it('shows the authenticator setup as a QR code drawn on the page', async () => {
    vi.stubGlobal('fetch', apiFake({
      'GET /api/auth/me': { status: 200, body: account('SET_UP_TOTP') },
      'POST /api/auth/totp/setup': { status: 200, body: {
        secret: 'JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP',
        otpauthUri: 'otpauth://totp/Adoption%20Platform:info%40happypaws.example?secret=JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP&issuer=Adoption%20Platform',
      } },
    }).fetchFn)
    const user = userEvent.setup()

    renderAt('/association/sign-in')
    await user.click(await screen.findByRole('button', { name: "I have an app, let's start" }))

    const qr = await screen.findByRole('img', { name: /QR code/ })
    expect(qr.tagName.toLowerCase()).toBe('svg')
    expect(qr.querySelector('path')?.getAttribute('d')).toMatch(/^M\d+ \d+h1v1h-1z/)
    expect(screen.getByText('JBSW Y3DP EHPK 3PXP JBSW Y3DP EHPK 3PXP')).toBeInTheDocument()
    expect(document.querySelector('img')).toBeNull()
  })

  it('lists the sessions, ends the others with the password, and logs out', async () => {
    const fake = apiFake({
      'GET /api/auth/me': { status: 200, body: account('NONE') },
      'GET /api/auth/sessions': [
        { status: 200, body: [
          { id: 'a1', loggedInAt: '2026-12-15T09:00:00Z', lastActiveAt: '2026-12-15T09:00:00Z', clientIp: '203.0.113.5',
            userAgent: 'Mozilla/5.0 (Windows NT 10.0) AppleWebKit/537.36 Chrome/140 Safari/537.36', current: true },
          { id: 'b2', loggedInAt: '2026-12-14T09:00:00Z', lastActiveAt: '2026-12-14T09:00:00Z', clientIp: '198.51.100.7',
            userAgent: 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605 Safari/605', current: false },
        ] },
        { status: 200, body: [
          { id: 'a1', loggedInAt: '2026-12-15T09:00:00Z', lastActiveAt: '2026-12-15T09:00:00Z', clientIp: '203.0.113.5', userAgent: null, current: true },
        ] },
      ],
      'POST /api/auth/sessions/end-others': { status: 200, body: { ended: 1 } },
      'POST /api/auth/logout': { status: 204 },
    })
    vi.stubGlobal('fetch', fake.fetchFn)
    const user = userEvent.setup()

    const router = renderAt('/association/account')
    expect(await screen.findByText('Safari on iOS')).toBeInTheDocument()
    expect(screen.getByText('This browser')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'End all other sessions' }))
    await user.type(screen.getByLabelText('Your password'), 'my passphrase')
    await user.click(screen.getByRole('button', { name: 'End all other sessions' }))

    expect(await screen.findByText('1 session ended.')).toBeInTheDocument()
    expect(fake.calls.find((call) => call.key === 'POST /api/auth/sessions/end-others')?.body).toEqual({ password: 'my passphrase' })

    await user.click(screen.getAllByRole('button', { name: 'Log out' })[0]!)
    expect(await screen.findByText(/You're logged out/)).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/association/sign-in')
  })

  it('goes back to the sign-in page when the session ends', async () => {
    vi.stubGlobal('fetch', apiFake({
      'GET /api/auth/me': { status: 200, body: account('NONE') },
      'GET /api/me/animals': { status: 401 },
      'GET /api/me/applications': { status: 401 },
    }).fetchFn)

    renderAt('/association')

    expect(await screen.findByText('Your session ended. Log in again to continue.')).toBeInTheDocument()
  })
})

describe('toAccount', () => {
  it('keeps only the known fields and rejects unknown steps', () => {
    expect(toAccount({ ...account('NONE'), extra: '<script>' })).toEqual(account('NONE'))
    expect(() => toAccount({ ...account('NONE'), nextStep: 'ADMIN' })).toThrow()
    expect(() => toAccount(null)).toThrow()
  })
})

describe('the password change form', () => {
  beforeEach(() => setCsrfCookie('token'))
  afterEach(() => vi.unstubAllGlobals())

  it("turns the API's field messages into sentences under the fields", async () => {
    vi.stubGlobal('fetch', apiFake({
      'GET /api/auth/me': { status: 200, body: account('NONE') },
      'GET /api/auth/sessions': { status: 200, body: [] },
      'POST /api/auth/password': { status: 400, body: { message: 'Validation failed', errors: { newPassword: "must not contain 'rescue'" } } },
    }).fetchFn)
    const user = userEvent.setup()

    renderAt('/association/account')
    await user.type(await screen.findByLabelText('Current password'), 'my passphrase')
    await user.type(screen.getByLabelText('New password'), 'rescue all the animals')
    await user.type(screen.getByLabelText('Repeat the new password'), 'rescue all the animals')
    await user.click(screen.getByRole('button', { name: 'Change password' }))

    expect(await screen.findByText("Must not contain 'rescue'.")).toBeInTheDocument()
    expect(screen.queryByText('Validation failed')).not.toBeInTheDocument()
  })
})
