import { afterEach, describe, expect, it, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { AnimalPage, animalLoader, initials } from './AnimalPage'
import { fakeFetch, setCsrfCookie, testAnimal } from '../test-data'

function renderAt(path: string) {
  const router = createMemoryRouter([{ path: '/animals/:id', element: <AnimalPage />, loader: animalLoader, hydrateFallbackElement: <p>Loading</p> }],
    { initialEntries: [path] })
  return render(<RouterProvider router={router} />)
}

describe('AnimalPage', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('shows the animal and the application form when it is available', async () => {
    vi.stubGlobal('fetch', fakeFetch({ status: 200, body: testAnimal() }).fetchFn)

    renderAt('/animals/2')

    expect(await screen.findByRole('heading', { name: 'Luna', level: 1 })).toBeInTheDocument()
    expect(screen.getByText('Happy Paws')).toBeInTheDocument()
    expect(screen.getByRole('img', { name: 'Photo of Luna' })).toHaveAttribute('src', '/images/luna.jpg')
    expect(screen.getByRole('button', { name: 'Send application' })).toBeInTheDocument()
  })

  it('has no form for an adopted animal', async () => {
    vi.stubGlobal('fetch', fakeFetch({ status: 200, body: testAnimal({ adoptionStatus: 'ADOPTED' }) }).fetchFn)

    renderAt('/animals/2')

    expect(await screen.findByText('Luna has already found a home.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Send application' })).not.toBeInTheDocument()
  })

  it('shows API text as text, never as HTML', async () => {
    vi.stubGlobal('fetch', fakeFetch({ status: 200, body: testAnimal({ name: '<img src=x onerror=alert(1)>', description: '<b>bold</b>' }) }).fetchFn)

    const { container } = renderAt('/animals/2')

    expect(await screen.findByRole('heading', { name: '<img src=x onerror=alert(1)>', level: 1 })).toBeInTheDocument()
    expect(container.querySelector('img[src="x"]')).toBeNull()
    expect(container.querySelector('b')).toBeNull()
  })

  it('shows "not found" for an unknown animal or a bad id', async () => {
    vi.stubGlobal('fetch', fakeFetch({ status: 404, body: { status: 404, message: 'Not found', errors: {} } }).fetchFn)
    renderAt('/animals/99')
    expect(await screen.findByRole('heading', { name: 'Page not found' })).toBeInTheDocument()
  })

  it('does not call the API for an id that is not a number', async () => {
    const { fetchFn, calls } = fakeFetch()
    vi.stubGlobal('fetch', fetchFn)
    renderAt('/animals/abc')
    expect(await screen.findByRole('heading', { name: 'Page not found' })).toBeInTheDocument()
    expect(calls).toHaveLength(0)
  })

  it('says when the animal cannot be loaded', async () => {
    vi.stubGlobal('fetch', fakeFetch({ status: 503, body: { status: 503, message: 'Service unavailable', errors: {} } }).fetchFn)
    renderAt('/animals/2')
    expect(await screen.findByRole('alert')).toHaveTextContent('Could not load this animal: Service unavailable')
  })

  it('shows the association by its initials', () => {
    expect(initials('Demo Rescue Association')).toBe('DR')
    expect(initials('paws')).toBe('P')
    expect(initials('  ')).toBe('?')
  })

  describe('application form', () => {
    async function fillAndSend(...answers: Parameters<typeof fakeFetch>) {
      setCsrfCookie('t')
      const fake = fakeFetch({ status: 200, body: testAnimal() }, ...answers)
      vi.stubGlobal('fetch', fake.fetchFn)
      renderAt('/animals/2')
      const user = userEvent.setup()
      await user.type(await screen.findByLabelText('Your name'), '  Rita Silva ')
      await user.type(screen.getByLabelText('Email'), 'rita@example.net')
      await user.click(screen.getByRole('button', { name: 'Send application' }))
      return fake.calls
    }

    it('sends trimmed values, leaves out empty optional fields and thanks the applicant', async () => {
      const calls = await fillAndSend({ status: 201, body: { id: 5 } })

      expect(await screen.findByRole('heading', { name: 'Application sent' })).toBeInTheDocument()
      expect(JSON.parse(calls[1]!.init!.body as string)).toEqual({ applicantName: 'Rita Silva', applicantEmail: 'rita@example.net' })
    })

    it('shows the API field errors next to the fields', async () => {
      await fillAndSend({ status: 400, body: { status: 400, message: 'Validation failed', errors: { applicantEmail: 'must be a well-formed email address', other: 'x' } } })

      expect(await screen.findByText('must be a well-formed email address')).toBeInTheDocument()
      expect(screen.getByLabelText('Email')).toHaveAttribute('aria-invalid', 'true')
      expect(screen.getByRole('alert')).toHaveTextContent('Please check the highlighted fields.')
    })

    it('shows a conflict as the API explains it', async () => {
      await fillAndSend({ status: 409, body: { status: 409, message: 'You already have a pending application for this animal.', errors: {} } })

      expect(await screen.findByRole('alert')).toHaveTextContent('You already have a pending application for this animal.')
    })

    it('says when to try again after too many applications', async () => {
      await fillAndSend({ status: 429, body: { status: 429, message: 'Too many requests', errors: {} }, headers: { 'Retry-After': '600' } })

      expect(await screen.findByRole('alert')).toHaveTextContent('Please try again in 10 minute(s).')
    })
  })
})
