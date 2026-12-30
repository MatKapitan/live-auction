import type { Auction, History, HistoryEntry, LiveEvent } from '../api/types'

/**
 * What the auction room shows.
 *
 * nextBefore: where "Show older bids" goes on, or null at the first bid.
 * loadedVersion: the version in the last answer of the server. Everything after it came as an event.
 */
export type Room = { auction: Auction; bids: HistoryEntry[]; nextBefore: number | null; loadedVersion: number }

/**
 * The one function for all news. Events can come late, twice or in the wrong order. The price only follows
 * a higher version, but the history takes every bid that it does not have yet.
 */
export function applyEvent(room: Room, event: LiveEvent): Room {
  const auction = event.version > room.auction.version ? changedAuction(room.auction, event) : room.auction
  const bids = event.type === 'BidPlaced' ? joined(room.bids, [toHistoryEntry(event)]) : room.bids
  return auction === room.auction && bids === room.bids ? room : { ...room, auction, bids }
}

/**
 * Puts a fresh answer of the server on the screen, without losing anything that is newer.
 *
 * @param shown what the screen shows now
 * @param events what has arrived since the connection was made. The answer may be older than these.
 */
export function applyLoad(shown: Room | undefined, loaded: Room, events: LiveEvent[]): Room {
  if (!shown) return events.reduce(applyEvent, loaded)
  const auction = shown.auction.version > loaded.auction.version ? shown.auction : loaded.auction
  return events.reduce(applyEvent, { ...loaded, auction, ...joinedHistory(shown, loaded) })
}

export function withOlderBids(room: Room, older: History): Room {
  return { ...room, bids: joined(room.bids, older.bids), nextBefore: older.nextBefore }
}

/** Is there a hole in the versions after this one? Then an event is lost, or still on its way. */
export function missesVersions(after: number, events: LiveEvent[]): boolean {
  const arrived = new Set(events.map((event) => event.version).filter((version) => version > after))
  return arrived.size > 0 && Math.max(...arrived) - after !== arrived.size
}

function changedAuction(auction: Auction, event: LiveEvent): Auction {
  switch (event.type) {
    case 'BidPlaced':
      return {
        ...auction,
        version: event.version,
        currentPriceCents: event.amountCents,
        minimumNextCents: event.minimumNextCents,
        maximumNextCents: event.maximumNextCents,
        currentBidderId: event.bidderId,
        currentBidderName: event.bidderName,
        endsAt: event.endsAt,
      }
    case 'AuctionClosed':
      return {
        ...auction,
        version: event.version,
        status: 'CLOSED',
        currentPriceCents: event.finalPriceCents,
        currentBidderId: event.winnerId,
        currentBidderName: event.winnerName,
      }
  }
}

function toHistoryEntry(event: LiveEvent & { type: 'BidPlaced' }): HistoryEntry {
  const { bidId, bidderId, bidderName, amountCents, version } = event
  return { bidId, bidderId, bidderName, amountCents, version, placedAt: event.occurredAt }
}

/** The server sends only the newest page. If it touches what we have, the older bids can stay. */
function joinedHistory(shown: Room, loaded: Room): History {
  const newestShown = shown.bids.at(0)
  const oldestLoaded = loaded.bids.at(-1)
  const touches = newestShown && oldestLoaded && newestShown.bidId >= oldestLoaded.bidId
  if (!touches && loaded.nextBefore !== null) return loaded // bids in the middle are missing, so start again
  return { bids: joined(loaded.bids, shown.bids), nextBefore: loaded.nextBefore && shown.nextBefore }
}

/** Newest first, every bid once. Returns the same list if there is nothing new. */
function joined(bids: HistoryEntry[], more: HistoryEntry[]): HistoryEntry[] {
  const known = new Set(bids.map((bid) => bid.bidId))
  const added = more.filter((bid) => !known.has(bid.bidId))
  return added.length === 0 ? bids : [...bids, ...added].sort((a, b) => b.bidId - a.bidId)
}
