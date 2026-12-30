import { expect, it } from 'vitest'
import { ApiError, ConnectionError } from '../api/client'
import { failureMessage, rejectMessage } from './messages'

it.each([
  ['BELOW_MINIMUM', 'Somebody was faster. The next bid must be at least €110.'],
  ['ABOVE_MAXIMUM', 'That is far above the current price. Check the amount.'],
  ['ALREADY_LEADING', 'You already have the highest bid.'],
  ['OWN_AUCTION', 'You cannot bid on your own auction.'],
  ['NOT_STARTED', 'This auction has not started yet.'],
  ['AUCTION_CLOSED', 'This auction has ended.'],
] as const)('explains %s', (reason, text) => {
  expect(rejectMessage(reason, 11_000)).toBe(text)
})

it('explains failures that are not an answer from the auction', () => {
  expect(failureMessage(new ApiError(503, null))).toBe('The auction is very busy. Try again.')
  expect(failureMessage(new ApiError(401, null))).toBe('You are logged out. Log in again to bid.')
  expect(failureMessage(new ConnectionError())).toBe(
    'No answer from the server, so we do not know if your bid arrived. Try again: it will not count twice.',
  )
})
