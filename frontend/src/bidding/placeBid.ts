import { ApiError, postJson } from '../api/client'
import type { RejectReason } from '../api/types'
import type { BidAttempt } from './bidAttempt'

/** A clear answer from the server. A rejection is a normal answer, not an error. */
export type BidAnswer =
  | { accepted: true; amountCents: number; version: number }
  | { accepted: false; reason: RejectReason; minimumNextCents: number }

export async function placeBid(auctionId: number, attempt: BidAttempt): Promise<BidAnswer> {
  try {
    const bid = await postJson<{ amountCents: number; version: number }>(`/api/auctions/${auctionId}/bids`, attempt)
    return { accepted: true, amountCents: bid.amountCents, version: bid.version }
  } catch (error) {
    if (error instanceof ApiError && error.status === 409) {
      const { reason, minimumNextCents } = error.body as { reason: RejectReason; minimumNextCents: number }
      return { accepted: false, reason, minimumNextCents }
    }
    throw error
  }
}
