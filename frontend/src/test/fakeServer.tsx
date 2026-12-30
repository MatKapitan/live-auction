import { QueryClientProvider } from '@tanstack/react-query'
import { render } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { vi } from 'vitest'
import { createQueryClient } from '../api/queryClient'
import type { Auction, AuctionClosed, BidPlaced, HistoryEntry, Me } from '../api/types'
import { routes } from '../routes'
import { FakeLive } from './fakeLive'

export type SentRequest = { method: string; path: string; body: string }
type Answer = Response | Promise<Response> | Error
type Handler = (request: SentRequest) => Answer

/** Answers requests like "GET /api/auctions/42". Everything a test does not mention answers 404. */
export function fakeServer(handlers: Record<string, Handler>) {
  const requests: SentRequest[] = []
  document.cookie = 'XSRF-TOKEN=token; path=/'
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    const request = { method: init?.method ?? 'GET', path, body: String(init?.body ?? '') }
    requests.push(request)
    const answer = await (handlers[`${request.method} ${path}`]?.(request) ?? new Response(null, { status: 404 }))
    if (answer instanceof Error) throw answer
    return answer
  })
  return { handlers, requests, live: new FakeLive() }
}

export const noContent = () => new Response(null, { status: 204 })
export const noConnection = () => new TypeError('Failed to fetch')

export function openPage(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  render(
    <QueryClientProvider client={createQueryClient({ retryDelay: 1 })}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

export const ana: Me = { id: 7, displayName: 'Demo bidder 7', role: 'DEMO' }

export function auctionWith(changes: Partial<Auction> = {}): Auction {
  const now = Date.now()
  return {
    id: 42,
    title: 'Old camera',
    imageKey: 'camera',
    sellerId: 1,
    sellerName: 'Demo bidder 1',
    status: 'OPEN',
    startPriceCents: 10_000,
    minIncrementCents: 500,
    currentPriceCents: 10_000,
    minimumNextCents: 10_500,
    maximumNextCents: 510_500,
    currentBidderId: 8,
    currentBidderName: 'Demo bidder 8',
    startsAt: new Date(now - 60_000).toISOString(),
    endsAt: new Date(now + 3_600_000).toISOString(),
    version: 1,
    serverTime: new Date(now).toISOString(),
    ...changes,
  }
}

export function historyEntry(changes: Partial<HistoryEntry> = {}): HistoryEntry {
  return {
    bidId: 1,
    bidderId: 8,
    bidderName: 'Demo bidder 8',
    amountCents: 10_000,
    placedAt: '2027-03-01T17:00:00Z',
    version: 1,
    ...changes,
  }
}

export function bidPlaced(changes: Partial<BidPlaced> = {}): BidPlaced {
  const amountCents = changes.amountCents ?? 10_500
  return {
    type: 'BidPlaced',
    eventId: crypto.randomUUID(),
    auctionId: 42,
    version: 2,
    bidId: 2,
    bidderId: 9,
    bidderName: 'Demo bidder 9',
    amountCents,
    minimumNextCents: amountCents + 500,
    maximumNextCents: amountCents + 500_500,
    endsAt: auctionWith().endsAt,
    occurredAt: '2027-03-01T17:30:00Z',
    ...changes,
  }
}

export function auctionClosed(changes: Partial<AuctionClosed> = {}): AuctionClosed {
  return {
    type: 'AuctionClosed',
    eventId: crypto.randomUUID(),
    auctionId: 42,
    version: 2,
    winnerId: 8,
    winnerName: 'Demo bidder 8',
    finalPriceCents: 10_000,
    occurredAt: '2027-03-01T18:00:00Z',
    ...changes,
  }
}
