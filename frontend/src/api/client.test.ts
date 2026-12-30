import { beforeEach, expect, it, vi } from 'vitest'
import { ApiError, ConnectionError, getJson, postForm, postJson } from './client'

const fetchMock = vi.fn<typeof fetch>()

beforeEach(() => {
  vi.stubGlobal('fetch', fetchMock.mockReset())
  document.cookie = 'XSRF-TOKEN=token-1; path=/'
})

function json(status: number, body: unknown) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
}

it('sends the CSRF token from the cookie as a header', async () => {
  fetchMock.mockResolvedValueOnce(json(201, { id: 1 }))

  await expect(postJson('/api/auctions', { title: 'Lamp' })).resolves.toEqual({ id: 1 })

  const [path, init] = fetchMock.mock.calls[0]
  expect(path).toBe('/api/auctions')
  expect(init?.body).toBe('{"title":"Lamp"}')
  expect(new Headers(init?.headers).get('X-XSRF-TOKEN')).toBe('token-1')
})

it('gets a token first when there is none, for example after logout', async () => {
  document.cookie = 'XSRF-TOKEN=; path=/; max-age=0'
  fetchMock.mockImplementationOnce(async () => {
    document.cookie = 'XSRF-TOKEN=token-2; path=/'
    return new Response(null, { status: 204 })
  })
  fetchMock.mockResolvedValueOnce(json(201, {}))

  await postJson('/api/auth/demo')

  expect(fetchMock.mock.calls.map(([path]) => path)).toEqual(['/api/auth/me', '/api/auth/demo'])
  expect(new Headers(fetchMock.mock.calls[1][1]?.headers).get('X-XSRF-TOKEN')).toBe('token-2')
})

it('sends the login as a form, because Spring Security does not read JSON', async () => {
  fetchMock.mockResolvedValueOnce(new Response(null, { status: 204 }))

  await postForm('/api/auth/login', { username: 'ana@example.test', password: 'a&b=c' })

  const body = fetchMock.mock.calls[0][1]?.body
  expect(body).toBeInstanceOf(URLSearchParams)
  expect(String(body)).toBe('username=ana%40example.test&password=a%26b%3Dc')
})

it('returns null for "no content"', async () => {
  fetchMock.mockResolvedValueOnce(new Response(null, { status: 204 }))

  await expect(getJson('/api/auth/me')).resolves.toBeNull()
})

it('keeps the status and the body of an error', async () => {
  fetchMock.mockResolvedValueOnce(json(400, { detail: 'The auction must end after it starts' }))

  const error = await postJson('/api/auctions', {}).catch((e: unknown) => e)

  expect(error).toBeInstanceOf(ApiError)
  expect(error).toMatchObject({ status: 400, body: { detail: 'The auction must end after it starts' } })
})

it('survives an error page that is not JSON', async () => {
  fetchMock.mockResolvedValueOnce(new Response('<h1>Bad Gateway</h1>', { status: 502 }))

  await expect(getJson('/api/auctions')).rejects.toMatchObject({ status: 502, body: null })
})

it('tells "no answer" apart from an error answer', async () => {
  fetchMock.mockRejectedValueOnce(new TypeError('Failed to fetch'))

  await expect(getJson('/api/auctions')).rejects.toBeInstanceOf(ConnectionError)
})
