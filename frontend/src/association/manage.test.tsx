import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { routes } from '../App'
import { apiFake, setCsrfCookie, testAnimal } from '../test-data'
import type { Account, Application } from '../types'

const me: Account = { id: 1, name: 'Happy Paws', email: 'info@happypaws.example', mustChangePassword: false, totpSetUp: true, nextStep: 'NONE' }
const signedIn = { 'GET /api/auth/me': { status: 200, body: me } }
const page = <T,>(content: T[]) => ({ content, page: 0, size: 20, totalElements: content.length, totalPages: content.length ? 1 : 0 })

function application(overrides: Partial<Application> = {}): Application {
  return {
    id: 10, applicantName: 'Ana Silva', applicantEmail: 'ana@example.com', applicantPhone: '+351 912 345 678',
    message: 'We have a garden.\nAnd time.', status: 'PENDING', createdAt: '2026-12-14T10:00:00Z', reviewedAt: null, animalId: 2,
    ...overrides,
  }
}

function renderAt(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  render(<RouterProvider router={router} />)
  return router
}

describe('managing animals', () => {
  beforeEach(() => setCsrfCookie('token'))
  afterEach(() => vi.unstubAllGlobals())

  it('adds an animal and goes back to the list with a message', async () => {
    const fake = apiFake({
      ...signedIn,
      'POST /api/animals': { status: 201, body: testAnimal({ id: 9, name: 'Nemo', photoUrl: null }) },
      'GET /api/me/animals': { status: 200, body: page([testAnimal({ id: 9, name: 'Nemo', photoUrl: null })]) },
    })
    vi.stubGlobal('fetch', fake.fetchFn)
    const user = userEvent.setup()

    const router = renderAt('/association/animals/new')
    await user.type(await screen.findByLabelText('Name'), '  Nemo ')
    await user.click(screen.getByRole('radio', { name: 'Cat' }))
    await user.click(screen.getByRole('radio', { name: 'Male' }))
    await user.selectOptions(screen.getByLabelText(/Size/), 'SMALL')
    await user.click(screen.getByRole('button', { name: 'Add animal' }))

    expect(await screen.findByText('Nemo was added.')).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/association/animals')
    expect(fake.calls.find((call) => call.key === 'POST /api/animals')?.body).toEqual({
      name: 'Nemo', description: null, photoUrl: null, species: 'CAT', sex: 'MALE', size: 'SMALL', birthDate: null,
    })
  })

  it('asks for species and sex before sending', async () => {
    const fake = apiFake(signedIn)
    vi.stubGlobal('fetch', fake.fetchFn)
    const user = userEvent.setup()

    renderAt('/association/animals/new')
    await user.type(await screen.findByLabelText('Name'), 'Nemo')
    await user.click(screen.getByRole('button', { name: 'Add animal' }))

    expect(screen.getAllByText('Choose one.')).toHaveLength(2)
    expect(fake.calls.some((call) => call.key === 'POST /api/animals')).toBe(false)
  })

  it('keeps the photo when editing, since the form has no photo field', async () => {
    const fake = apiFake({
      ...signedIn,
      'GET /api/animals/2': { status: 200, body: testAnimal() },
      'PUT /api/animals/2': { status: 200, body: testAnimal({ description: 'Loves naps.' }) },
      'GET /api/me/animals': { status: 200, body: page([testAnimal()]) },
    })
    vi.stubGlobal('fetch', fake.fetchFn)
    const user = userEvent.setup()

    renderAt('/association/animals/2')
    const description = await screen.findByLabelText(/Description/)
    expect(screen.getByRole('radio', { name: 'Cat' })).toBeChecked()
    await user.clear(description)
    await user.type(description, 'Loves naps.')
    await user.click(screen.getByRole('button', { name: 'Save changes' }))

    expect(await screen.findByText('Luna was saved.')).toBeInTheDocument()
    expect(fake.calls.find((call) => call.key === 'PUT /api/animals/2')?.body).toMatchObject({
      photoUrl: '/images/luna.jpg', description: 'Loves naps.', birthDate: '2023-05-10',
    })
  })

  it("won't edit another association's animal", async () => {
    vi.stubGlobal('fetch', apiFake({
      ...signedIn,
      'GET /api/animals/2': { status: 200, body: testAnimal({ association: { id: 99, name: 'Other' } }) },
    }).fetchFn)

    renderAt('/association/animals/2')

    expect(await screen.findByRole('alert')).toHaveTextContent('This animal belongs to another association.')
  })

  it('shows the API field errors next to the fields', async () => {
    vi.stubGlobal('fetch', apiFake({
      ...signedIn,
      'POST /api/animals': { status: 400, body: { message: 'Validation failed', errors: { birthDate: 'must be a date in the past or in the present' } } },
    }).fetchFn)
    const user = userEvent.setup()

    renderAt('/association/animals/new')
    await user.type(await screen.findByLabelText('Name'), 'Nemo')
    await user.click(screen.getByRole('radio', { name: 'Dog' }))
    await user.click(screen.getByRole('radio', { name: 'Female' }))
    await user.click(screen.getByRole('button', { name: 'Add animal' }))

    expect(await screen.findByText('Must be a date in the past or in the present.')).toBeInTheDocument()
    expect(screen.queryByText('Validation failed')).not.toBeInTheDocument()
  })

  it('marks an animal as adopted after confirming', async () => {
    const fake = apiFake({
      ...signedIn,
      'GET /api/me/animals': [{ status: 200, body: page([testAnimal()]) }, { status: 200, body: page([testAnimal({ adoptionStatus: 'ADOPTED' })]) }],
      'PATCH /api/animals/2/status': { status: 200, body: testAnimal({ adoptionStatus: 'ADOPTED' }) },
    })
    vi.stubGlobal('fetch', fake.fetchFn)
    const user = userEvent.setup()

    renderAt('/association/animals')
    await user.click(await screen.findByRole('button', { name: 'Mark adopted' }))
    const confirm = screen.getByRole('group', { name: 'Mark Luna as adopted' })
    expect(confirm).toHaveTextContent('Its pending applications are rejected.')
    await user.click(within(confirm).getByRole('button', { name: 'Mark adopted' }))

    expect(await screen.findByText('Luna is marked as adopted.')).toBeInTheDocument()
    expect(fake.calls.find((call) => call.key === 'PATCH /api/animals/2/status')?.body).toEqual({ adoptionStatus: 'ADOPTED' })
    expect(await screen.findByRole('button', { name: 'Mark available' })).toBeInTheDocument()
  })

  it('explains why an animal with applications cannot be deleted', async () => {
    vi.stubGlobal('fetch', apiFake({
      ...signedIn,
      'GET /api/me/animals': { status: 200, body: page([testAnimal()]) },
      'DELETE /api/animals/2': { status: 409, body: { message: 'Conflict' } },
    }).fetchFn)
    const user = userEvent.setup()

    renderAt('/association/animals')
    await user.click(await screen.findByRole('button', { name: 'Delete' }))
    await user.click(within(screen.getByRole('group', { name: 'Delete Luna' })).getByRole('button', { name: 'Delete' }))

    expect(await screen.findByRole('alert')).toHaveTextContent("Luna has adoption applications, so it can't be deleted. Mark it as adopted instead.")
  })
})

describe('reviewing applications', () => {
  beforeEach(() => setCsrfCookie('token'))
  afterEach(() => vi.unstubAllGlobals())

  it('shows the waiting applications with contact details as text', async () => {
    const fake = apiFake({
      ...signedIn,
      'GET /api/me/applications': { status: 200, body: page([application({ message: '<img src=x onerror=alert(1)>' })]) },
      'GET /api/me/animals': { status: 200, body: page([testAnimal()]) },
    })
    vi.stubGlobal('fetch', fake.fetchFn)

    renderAt('/association/applications')

    expect(await screen.findByRole('heading', { name: 'Ana Silva' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Luna' })).toHaveAttribute('href', '/animals/2')
    expect(screen.getByRole('link', { name: 'ana@example.com' })).toHaveAttribute('href', 'mailto:ana@example.com')
    expect(screen.getByRole('link', { name: '+351 912 345 678' })).toHaveAttribute('href', 'tel:+351912345678')
    expect(screen.getByText('<img src=x onerror=alert(1)>')).toBeInTheDocument()
    expect(document.querySelector('img[src="x"]')).toBeNull()
    expect(fake.calls.find((call) => call.key === 'GET /api/me/applications')).toBeDefined()
  })

  it('approves after a confirmation that says what else happens', async () => {
    const fake = apiFake({
      ...signedIn,
      'GET /api/me/applications': [
        { status: 200, body: page([application(), application({ id: 11, applicantName: 'Rui Costa' })]) },
        { status: 200, body: page([]) },
      ],
      'GET /api/me/animals': { status: 200, body: page([testAnimal()]) },
      'PATCH /api/applications/10/approve': { status: 200, body: application({ status: 'APPROVED' }) },
    })
    vi.stubGlobal('fetch', fake.fetchFn)
    const user = userEvent.setup()

    renderAt('/association/applications')
    const card = (await screen.findByRole('heading', { name: 'Ana Silva' })).closest('li')!
    await user.click(within(card).getByRole('button', { name: 'Approve' }))
    const confirm = within(card).getByRole('group', { name: 'Confirm approval' })
    expect(confirm).toHaveTextContent('Luna is marked as adopted and the other waiting application is rejected.')
    await user.click(within(confirm).getByRole('button', { name: 'Approve' }))

    expect(await screen.findByText('Approved: Luna goes to Ana Silva, and is now marked as adopted.')).toBeInTheDocument()
    expect(fake.calls.some((call) => call.key === 'PATCH /api/applications/10/approve')).toBe(true)
    expect(await screen.findByText('Nothing waiting')).toBeInTheDocument()
  })

  it('keeps the chosen tab in the address', async () => {
    const fake = apiFake({
      ...signedIn,
      'GET /api/me/applications': { status: 200, body: page([application({ status: 'REJECTED', reviewedAt: '2026-12-15T10:00:00Z' })]) },
      'GET /api/me/animals': { status: 200, body: page([testAnimal()]) },
    })
    vi.stubGlobal('fetch', fake.fetchFn)
    const user = userEvent.setup()

    const router = renderAt('/association/applications')
    await screen.findByRole('heading', { name: 'Ana Silva' })
    await user.click(screen.getByRole('button', { name: 'Rejected' }))

    expect(router.state.location.search).toBe('?status=REJECTED')
    expect(await screen.findByText('Rejected', { selector: '.status-pill' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Approve' })).not.toBeInTheDocument()
  })
})
