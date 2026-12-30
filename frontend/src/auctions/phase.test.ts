import { expect, it } from 'vitest'
import { phaseOf } from './phase'

const START = '2027-03-01T17:00:00Z'
const END = '2027-03-01T18:00:00Z'

it.each([
  ['SCHEDULED', '2027-03-01T16:59:59Z', 'scheduled'],
  ['SCHEDULED', START, 'starting'], // the server opens it within a second
  ['OPEN', '2027-03-01T17:30:00Z', 'open'],
  ['OPEN', END, 'closing'], // time is up, the server has not closed it yet
  ['CLOSED', END, 'closed'],
  ['CLOSED', '2027-03-01T17:30:00Z', 'closed'], // even if our clock is behind
] as const)('%s at %s is "%s"', (status, now, phase) => {
  expect(phaseOf({ status, startsAt: START, endsAt: END }, Date.parse(now))).toBe(phase)
})
