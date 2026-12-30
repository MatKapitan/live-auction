import { expect, it } from 'vitest'
import { formatTimeLeft } from './time'

const SECOND = 1000
const MINUTE = 60 * SECOND
const HOUR = 60 * MINUTE

it.each([
  [2 * 24 * HOUR + 4 * HOUR + 59 * MINUTE, '2d 4h'],
  [3 * HOUR + 5 * MINUTE + 9 * SECOND, '3h 05m'],
  [HOUR, '1h 00m'],
  [HOUR - 1, '1h 00m'],
  [HOUR - SECOND, '59:59'],
  [4 * MINUTE + 9 * SECOND, '4:09'],
  [7 * SECOND, '0:07'],
  [1, '0:01'], // still open, so never 0:00
  [0, '0:00'],
  [-5 * SECOND, '0:00'],
])('shows %i ms as %s', (ms, text) => {
  expect(formatTimeLeft(ms)).toBe(text)
})
