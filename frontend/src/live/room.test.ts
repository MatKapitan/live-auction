import { describe, expect, it } from 'vitest'
import { auctionClosed, auctionWith, bidPlaced, historyEntry } from '../test/fakeServer'
import { applyEvent, applyLoad, missesVersions, type Room, withOlderBids } from './room'

/** Version 1 with one bid, like the auction in fakeServer. */
const room = (changes: Partial<Room> = {}): Room => ({
  auction: auctionWith(),
  bids: [historyEntry()],
  nextBefore: null,
  loadedVersion: 1,
  ...changes,
})

const bid = (version: number) => bidPlaced({ version, bidId: version, amountCents: version * 10_000 })
const versions = (state: Room) => state.bids.map((entry) => entry.version)
const entries = (...ids: number[]) => ids.map((id) => historyEntry({ bidId: id, version: id }))

describe('applyEvent', () => {
  it('shows a new bid in the price, the next valid bids and the history', () => {
    const event = bidPlaced({
      version: 2,
      bidId: 5,
      bidderId: 9,
      bidderName: 'Cem',
      amountCents: 20_000,
      minimumNextCents: 20_500,
      maximumNextCents: 520_500,
      occurredAt: '2027-03-01T17:30:00Z',
    })

    const { auction, bids } = applyEvent(room(), event)

    expect(auction).toMatchObject({
      version: 2,
      currentPriceCents: 20_000,
      minimumNextCents: 20_500,
      maximumNextCents: 520_500,
      currentBidderId: 9,
      currentBidderName: 'Cem',
      title: 'Old camera',
    })
    expect(bids[0]).toEqual({
      bidId: 5,
      bidderId: 9,
      bidderName: 'Cem',
      amountCents: 20_000,
      placedAt: '2027-03-01T17:30:00Z',
      version: 2,
    })
    expect(bids).toHaveLength(2)
  })

  it('changes nothing when the same event comes again', () => {
    const once = applyEvent(room(), bid(2))

    expect(applyEvent(once, bid(2))).toBe(once)
  })

  it('keeps the newer price when an older event comes late, but adds its bid to the history', () => {
    const state = [bid(3), bid(2)].reduce(applyEvent, room())

    expect(state.auction).toMatchObject({ version: 3, currentPriceCents: 30_000 })
    expect(versions(state)).toEqual([3, 2, 1])
  })

  it('gives the same result for every order of the events', () => {
    const [start, two, three, four] = [room(), bid(2), bid(3), bid(4)]
    const inOrder = [two, three, four].reduce(applyEvent, start)

    expect([four, two, three].reduce(applyEvent, start)).toEqual(inOrder)
    expect([three, four, three, two].reduce(applyEvent, start)).toEqual(inOrder)
  })

  it('shows the winner', () => {
    const { auction } = applyEvent(room(), auctionClosed({ version: 2, winnerId: 8, winnerName: 'Demo bidder 8' }))

    expect(auction).toMatchObject({ version: 2, status: 'CLOSED', currentBidderId: 8, currentPriceCents: 10_000 })
  })

  it('stays closed and shows the last price when the last bid comes after the end', () => {
    const closed = auctionClosed({ version: 3, winnerId: 9, winnerName: 'Cem', finalPriceCents: 20_000 })

    const state = [closed, bid(2)].reduce(applyEvent, room())

    expect(state.auction).toMatchObject({ status: 'CLOSED', currentPriceCents: 20_000, currentBidderName: 'Cem' })
    expect(versions(state)).toEqual([2, 1])
  })
})

describe('missesVersions', () => {
  it.each([
    [[2, 3], false],
    [[3, 2], false],
    [[3], true],
    [[2, 4], true],
    [[], false],
    [[1], false],
  ])('after version 1, the events %j: %s', (arrived, expected) => {
    expect(missesVersions(1, arrived.map(bid))).toBe(expected)
  })
})

describe('applyLoad', () => {
  it('uses the answer of the server when there is nothing else', () => {
    const loaded = room()

    expect(applyLoad(undefined, loaded, [])).toEqual(loaded)
  })

  it('does not lose an event that came while the answer was on its way', () => {
    const state = applyLoad(undefined, room(), [bid(2)])

    expect(state.auction.currentPriceCents).toBe(20_000)
    expect(versions(state)).toEqual([2, 1])
  })

  it('does not go back when an old answer comes after a newer event', () => {
    const shown = applyEvent(room(), bid(2))

    expect(applyLoad(shown, room(), [])).toEqual(shown)
  })

  it('keeps older bids that the person has already opened', () => {
    const shown = room({ bids: entries(12, 11, 10, 3, 2, 1), nextBefore: null })
    const loaded = room({ bids: entries(13, 12, 11), nextBefore: 11 })

    const state = applyLoad(shown, loaded, [])

    expect(versions(state)).toEqual([13, 12, 11, 10, 3, 2, 1])
    expect(state.nextBefore).toBeNull()
  })

  it('starts the history again when bids in the middle are missing', () => {
    const shown = room({ bids: entries(3, 2, 1), nextBefore: null })
    const loaded = room({ bids: entries(13, 12, 11), nextBefore: 11 })

    expect(applyLoad(shown, loaded, [])).toEqual(loaded)
  })

  it('fills a hole that a lost event left behind', () => {
    const shown = [bid(2), bid(4)].reduce(applyEvent, room())
    const loaded = room({ auction: auctionWith({ version: 4 }), bids: entries(4, 3, 2, 1), loadedVersion: 4 })

    const state = applyLoad(shown, loaded, [])

    expect(versions(state)).toEqual([4, 3, 2, 1])
    expect(state.loadedVersion).toBe(4)
  })
})

it('adds older bids once, at the end', () => {
  const state = withOlderBids(room({ bids: entries(13, 12, 11), nextBefore: 11 }), {
    bids: entries(11, 10, 9),
    nextBefore: 9,
  })

  expect(versions(state)).toEqual([13, 12, 11, 10, 9])
  expect(state.nextBefore).toBe(9)
})
