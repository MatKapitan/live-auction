import { afterEach, expect, it, vi } from 'vitest'
import { serverNow, syncServerClock } from './serverClock'

afterEach(() => vi.useRealTimers())

it('follows the server even when the clock of this computer is an hour wrong', () => {
  vi.useFakeTimers({ now: new Date('2027-03-01T18:00:00Z') })

  syncServerClock('2027-03-01T17:00:00Z')
  vi.advanceTimersByTime(5000)

  expect(new Date(serverNow()).toISOString()).toBe('2027-03-01T17:00:05.000Z')
})
