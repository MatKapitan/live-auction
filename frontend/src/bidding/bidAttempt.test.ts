import { expect, it } from 'vitest'
import { attemptFor } from './bidAttempt'

it('gives every new bid its own id', () => {
  expect(attemptFor(null, 10_500).clientBidId).not.toBe(attemptFor(null, 10_500).clientBidId)
})

it('repeats the same bid while there is no clear answer', () => {
  const unanswered = attemptFor(null, 10_500)

  expect(attemptFor(unanswered, 10_500)).toBe(unanswered)
})

it('is a new bid when the amount is different', () => {
  const unanswered = attemptFor(null, 10_500)
  const next = attemptFor(unanswered, 11_000)

  expect(next.amountCents).toBe(11_000)
  expect(next.clientBidId).not.toBe(unanswered.clientBidId)
})
