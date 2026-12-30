import type { Auction } from '../api/types'

/** The status of an auction plus the two short moments in which we wait for the server. */
export type Phase = 'scheduled' | 'starting' | 'open' | 'closing' | 'closed'

export function phaseOf(auction: Pick<Auction, 'status' | 'startsAt' | 'endsAt'>, now: number): Phase {
  switch (auction.status) {
    case 'SCHEDULED':
      return now < Date.parse(auction.startsAt) ? 'scheduled' : 'starting'
    case 'OPEN':
      return now < Date.parse(auction.endsAt) ? 'open' : 'closing'
    case 'CLOSED':
      return 'closed'
  }
}
