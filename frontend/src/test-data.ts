import type { Animal } from './types'

export function testAnimal(overrides: Partial<Animal> = {}): Animal {
  return {
    id: 2, name: 'Luna', description: 'Calm and friendly.', photoUrl: '/images/luna.jpg', species: 'CAT', size: 'SMALL',
    sex: 'FEMALE', birthDate: '2023-05-10', adoptionStatus: 'AVAILABLE', association: { id: 1, name: 'Happy Paws' },
    ...overrides,
  }
}

/**
 * jsdom won't store a __Host- cookie (it needs Secure and HTTPS), so tests stand in for the browser's cookie
 * jar. null: no cookie.
 */
export function setCsrfCookie(token: string | null) {
  Object.defineProperty(document, 'cookie', {
    configurable: true,
    get: () => (token === null ? '' : `other=1; __Host-XSRF-TOKEN=${token}`),
  })
}

/** A fetch stand-in: answers each call with the next response and records the calls. */
export function fakeFetch(...responses: Array<{ status: number; body?: unknown; headers?: Record<string, string> }>) {
  const calls: Array<{ url: string; init: RequestInit | undefined }> = []
  const queue = [...responses]
  const fetchFn = async (url: string, init?: RequestInit) => {
    calls.push({ url, init })
    const next = queue.shift() ?? { status: 500 }
    return new Response(next.body === undefined ? null : JSON.stringify(next.body),
      { status: next.status, headers: { 'Content-Type': 'application/json', ...next.headers } })
  }
  return { fetchFn, calls }
}

export type Answer = { status: number; body?: unknown }

/**
 * A fetch stand-in that answers by "METHOD /path" (query left out). A handler that's a list answers with its
 * items in turn and then keeps answering with the last one.
 */
export function apiFake(handlers: Record<string, Answer | Answer[]>) {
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
