import { ApiError, isTooMany } from '../api/client'
import type { RejectReason } from '../api/types'
import { formatEuros } from '../lib/money'

export function rejectMessage(reason: RejectReason, minimumNextCents: number): string {
  switch (reason) {
    case 'BELOW_MINIMUM':
      return `Somebody was faster. The next bid must be at least ${formatEuros(minimumNextCents)}.`
    case 'ABOVE_MAXIMUM':
      return 'That is far above the current price. Check the amount.'
    case 'ALREADY_LEADING':
      return 'You already have the highest bid.'
    case 'OWN_AUCTION':
      return 'You cannot bid on your own auction.'
    case 'NOT_STARTED':
      return 'This auction has not started yet.'
    case 'AUCTION_CLOSED':
      return 'This auction has ended.'
  }
}

export function failureMessage(error: Error): string {
  if (isTooMany(error)) return 'That was very fast. Wait a moment, then try again.'
  if (error instanceof ApiError) {
    if (error.status === 503) return 'The auction is very busy. Try again.'
    if (error.status === 401) return 'You are logged out. Log in again to bid.'
    if (error.status < 500) return 'The server did not accept this bid. Reload the page and try again.'
  }
  return 'No answer from the server, so we do not know if your bid arrived. Try again: it will not count twice.'
}
