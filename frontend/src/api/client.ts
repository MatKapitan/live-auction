import { syncRoughly } from '../lib/serverClock'

/** The server answered, but with an error. */
export class ApiError extends Error {
  readonly status: number
  readonly body: unknown

  constructor(status: number, body: unknown) {
    super(`The server answered ${status}`)
    this.status = status
    this.body = body
  }
}

/** The server refused because of its rate limits. */
export function isTooMany(error: Error): boolean {
  return error instanceof ApiError && error.status === 429
}

/** No answer at all. We do not know whether the request arrived. */
export class ConnectionError extends Error {
  constructor() {
    super('No answer from the server')
  }
}

const TIMEOUT_MS = 10_000

export async function getJson<T>(path: string): Promise<T> {
  return read(await send(path, {}))
}

export async function postJson<T>(path: string, body?: unknown): Promise<T> {
  return post(path, body === undefined ? undefined : JSON.stringify(body), { 'Content-Type': 'application/json' })
}

/** For the login: Spring Security reads form fields, not JSON. The browser adds the right Content-Type. */
export async function postForm(path: string, fields: Record<string, string>): Promise<void> {
  await post(path, new URLSearchParams(fields), {})
}

/**
 * The server sends the CSRF token as a cookie and expects it back as a header. Another website can make
 * the browser send our cookies, but it cannot read them, so it cannot send the header.
 */
async function post<T>(path: string, body: BodyInit | undefined, headers: Record<string, string>): Promise<T> {
  if (!csrfToken()) await send('/api/auth/me', {})
  return read(await send(path, { method: 'POST', body, headers: { ...headers, 'X-XSRF-TOKEN': csrfToken() ?? '' } }))
}

function csrfToken(): string | undefined {
  return /(?:^|; )XSRF-TOKEN=([^;]+)/.exec(document.cookie)?.[1]
}

async function send(path: string, init: RequestInit): Promise<Response> {
  try {
    const response = await fetch(path, { ...init, signal: AbortSignal.timeout(TIMEOUT_MS) })
    syncRoughly(response.headers.get('Date'))
    return response
  } catch {
    throw new ConnectionError()
  }
}

/** "No content" becomes null. */
async function read<T>(response: Response): Promise<T> {
  const text = await response.text()
  if (response.ok) return (text ? JSON.parse(text) : null) as T
  throw new ApiError(response.status, parseOrNull(text))
}

function parseOrNull(text: string): unknown {
  try {
    return JSON.parse(text)
  } catch {
    return null
  }
}
