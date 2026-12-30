/** One bid. The server recognises the id, so sending the same attempt again never makes a second bid. */
export type BidAttempt = { amountCents: number; clientBidId: string }

/** @param unanswered the last bid, if the server has not given a clear answer to it */
export function attemptFor(unanswered: BidAttempt | null, amountCents: number): BidAttempt {
  if (unanswered?.amountCents === amountCents) return unanswered
  return { amountCents, clientBidId: crypto.randomUUID() }
}
