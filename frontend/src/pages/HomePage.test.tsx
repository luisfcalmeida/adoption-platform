import { afterEach, describe, expect, it, vi } from 'vitest'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider, useLocation } from 'react-router'
import { HomePage } from './HomePage'
import { fakeFetch, testAnimal } from '../test-data'

const page = (content: unknown[], totalElements = content.length) => ({ status: 200, body: { content, page: 0, size: 12, totalElements, totalPages: 1 } })

function ShowLocation() {
  const location = useLocation()
  return <output data-testid="location">{location.search}</output>
}

function renderAt(path: string) {
  const router = createMemoryRouter([{ path: '/', element: <><HomePage /><ShowLocation /></> }], { initialEntries: [path] })
  return render(<RouterProvider router={router} />)
}

/** The API answers every list request with the same page; the calls show which filters were asked for. */
function answerEveryList(answer: ReturnType<typeof page>) {
  const calls: string[] = []
  vi.stubGlobal('fetch', async (url: string) => {
    calls.push(url)
    return new Response(JSON.stringify(answer.body), { status: answer.status, headers: { 'Content-Type': 'application/json' } })
  })
  return calls
}

describe('HomePage', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('shows how many animals are available and lists the animals', async () => {
    answerEveryList(page([testAnimal(), testAnimal({ id: 3, name: 'Rocky', adoptionStatus: 'ADOPTED', photoUrl: null })], 7))

    renderAt('/')

    expect(await screen.findByText('7 available')).toBeInTheDocument()
    await screen.findByRole('heading', { name: 'Luna' })
    const list = screen.getAllByRole('list').at(-1)!
    expect(within(list).getByRole('heading', { name: 'Luna' })).toBeInTheDocument()
    expect(within(list).getByRole('link', { name: /Rocky/ })).toHaveAttribute('href', '/animals/3')
    expect(within(list).getByRole('img', { name: 'No photo of Rocky' })).toBeInTheDocument()
    expect(within(list).getByText('Adopted')).toBeInTheDocument()
  })

  it('asks the API for the filters in the address', async () => {
    const calls = answerEveryList(page([testAnimal()]))

    renderAt('/?species=CAT&size=SMALL&available=1&page=2')

    await screen.findByRole('heading', { name: 'Luna' })
    expect(calls).toContain('/api/animals?page=2&size=12&species=CAT&animalSize=SMALL&adoptionStatus=AVAILABLE')
  })

  it('ignores filter values it does not know', async () => {
    const calls = answerEveryList(page([testAnimal()]))

    renderAt('/?species=DRAGON&size=%27%20OR%201%3D1&page=abc')

    await screen.findByRole('heading', { name: 'Luna' })
    expect(calls).toContain('/api/animals?page=0&size=12')
  })

  it('changes the filters from the buttons and starts again from the first page', async () => {
    const calls = answerEveryList(page([testAnimal()]))
    renderAt('/?page=1')
    await screen.findByRole('heading', { name: 'Luna' })
    const user = userEvent.setup()

    await user.click(screen.getByRole('button', { name: 'Dogs' }))
    await user.click(screen.getByRole('button', { name: 'Available only' }))

    expect(screen.getByTestId('location')).toHaveTextContent('?species=DOG&available=1')
    expect(screen.getByRole('button', { name: 'Dogs' })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByRole('button', { name: 'Available only' })).toHaveAttribute('aria-pressed', 'true')
    expect(calls.at(-1)).toBe('/api/animals?page=0&size=12&species=DOG&adoptionStatus=AVAILABLE')
  })

  it('searches from the hero', async () => {
    answerEveryList(page([testAnimal()]))
    renderAt('/')
    await screen.findByRole('heading', { name: 'Luna' })
    const user = userEvent.setup()
    const search = screen.getByRole('search', { name: 'Find an animal' })

    await user.selectOptions(within(search).getByLabelText('Species'), 'DOG')
    await user.selectOptions(within(search).getByLabelText('Size'), 'LARGE')
    await user.click(within(search).getByRole('button', { name: 'Find a friend' }))

    expect(screen.getByTestId('location')).toHaveTextContent('?species=DOG&size=LARGE')
  })

  it('offers to clear filters that match nothing', async () => {
    answerEveryList(page([]))
    renderAt('/?species=OTHER')

    expect(await screen.findByText('No animals match these filters.')).toBeInTheDocument()
    await userEvent.setup().click(screen.getByRole('button', { name: 'Clear filters' }))
    expect(screen.getByTestId('location')).toBeEmptyDOMElement()
  })

  it('reports a list that cannot be loaded', async () => {
    vi.stubGlobal('fetch', fakeFetch({ status: 503, body: { status: 503, message: 'Service unavailable', errors: {} } },
      { status: 503, body: { status: 503, message: 'Service unavailable', errors: {} } }).fetchFn)

    renderAt('/')

    expect(await screen.findByRole('alert')).toHaveTextContent('Could not load the animals: Service unavailable')
  })
})
