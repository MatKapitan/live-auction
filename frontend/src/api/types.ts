/** The JSON of the backend. All amounts are cents, all times are ISO texts in UTC. */

export type AuctionStatus = 'SCHEDULED' | 'OPEN' | 'CLOSED'

export type Auction = {
  id: number
  title: string
  imageKey: string
  sellerId: number
  sellerName: string
  status: AuctionStatus
  startPriceCents: number
  minIncrementCents: number
  currentPriceCents: number
  minimumNextCents: number
  maximumNextCents: number
  currentBidderId: number | null
  currentBidderName: string | null
  startsAt: string
  endsAt: string
  version: number
  serverTime: string
}

export type NewAuction = {
  title: string
  imageKey: string
  startPriceCents: number
  minIncrementCents: number
  startsAt: string | null
  endsAt: string
}

export type HistoryEntry = {
  bidId: number
  bidderId: number
  bidderName: string
  amountCents: number
  placedAt: string
  version: number
}

export type History = { bids: HistoryEntry[]; nextBefore: number | null }

export type RejectReason = 'NOT_STARTED' | 'AUCTION_CLOSED' | 'OWN_AUCTION' | 'ALREADY_LEADING' | 'BELOW_MINIMUM' | 'ABOVE_MAXIMUM'

export type MyBid = {
  auctionId: number
  title: string
  imageKey: string
  myHighestCents: number
  currentPriceCents: number
  endsAt: string
  result: 'WINNING' | 'LOSING' | 'WON' | 'LOST'
}

export type Me = { id: number; displayName: string; role: 'USER' | 'DEMO' }
