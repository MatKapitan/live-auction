import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import {
  ana,
  auctionClosed,
  auctionWith,
  bidPlaced,
  fakeServer,
  historyEntry,
  noConnection,
  noContent,
  openPage,
} from '../test/fakeServer'

const ROOM = 'GET /api/auctions/42'
const HISTORY = 'GET /api/auctions/42/bids?size=10'

const history = async () => within(await screen.findByRole('list', { name: 'Bid history' }))

it('shows price, leader and history, and marks my own bids', async () => {
  fakeServer({
    'GET /api/auth/me': () => Response.json(ana),
    [ROOM]: () => Response.json(auctionWith({ currentPriceCents: 11_000, minimumNextCents: 11_500 })),
    [HISTORY]: () =>
      Response.json({
        bids: [
          historyEntry({ bidId: 2, amountCents: 11_000, version: 2 }),
          historyEntry({ bidId: 1, bidderId: ana.id, bidderName: ana.displayName }),
        ],
        nextBefore: null,
      }),
  })
  openPage('/auctions/42')

  expect(await screen.findByRole('heading', { name: 'Old camera' })).toBeInTheDocument()
  expect(screen.getByLabelText('Current price')).toHaveTextContent('€110')
  const entries = await (await history()).findAllByRole('listitem')
  expect(entries[0]).toHaveTextContent('Demo bidder 8')
  expect(entries[1]).toHaveTextContent('You')
  expect(await screen.findByRole('button', { name: 'Bid €115' })).toBeEnabled()
})

it('asks the server for news while there is no live connection, up to the last bid', async () => {
  let ended = false
  const first = historyEntry()
  const last = historyEntry({ bidId: 2, bidderId: 9, bidderName: 'Demo bidder 9', amountCents: 20_000, version: 2 })
  const server = fakeServer({
    'GET /api/auth/me': noContent,
    [ROOM]: () =>
      Response.json(
        ended
          ? auctionWith({ status: 'CLOSED', currentPriceCents: 20_000, currentBidderId: 9, currentBidderName: 'Demo bidder 9', version: 3 })
          : auctionWith(),
      ),
    [HISTORY]: () => Response.json({ bids: ended ? [last, first] : [first], nextBefore: null }),
  })
  server.live.reachable = false
  openPage('/auctions/42')
  await (await history()).findByText('Demo bidder 8')

  ended = true

  expect(await screen.findByText('Demo bidder 9 won this auction.', {}, { timeout: 4000 })).toBeInTheDocument()
  expect(await (await history()).findByText('Demo bidder 9')).toBeInTheDocument()
})

it('does not offer the demo login before it knows who is there', async () => {
  let answer: (response: Response) => void = () => {}
  fakeServer({
    'GET /api/auth/me': () => new Promise((resolve) => (answer = resolve)),
    [ROOM]: () => Response.json(auctionWith()),
    [HISTORY]: () => Response.json({ bids: [], nextBefore: null }),
  })
  openPage('/auctions/42')

  await screen.findByRole('heading', { name: 'Old camera' })
  expect(screen.queryByRole('button', { name: 'Enter as demo bidder' })).not.toBeInTheDocument()

  answer(Response.json(ana))
  expect(await screen.findByRole('button', { name: 'Bid €105' })).toBeEnabled()
})

it('loads older bids on request', async () => {
  fakeServer({
    'GET /api/auth/me': noContent,
    [ROOM]: () => Response.json(auctionWith()),
    [HISTORY]: () => Response.json({ bids: [historyEntry({ bidId: 11, amountCents: 20_000 })], nextBefore: 11 }),
    'GET /api/auctions/42/bids?size=10&before=11': () =>
      Response.json({ bids: [historyEntry({ bidId: 1, amountCents: 10_000 })], nextBefore: null }),
  })
  openPage('/auctions/42')

  await userEvent.click(await screen.findByRole('button', { name: 'Show older bids' }))

  await waitFor(async () => expect((await history()).getAllByRole('listitem')).toHaveLength(2))
  expect(screen.queryByRole('button', { name: 'Show older bids' })).not.toBeInTheDocument()
})

it.each(['/auctions/999', '/auctions/abc'])('says that %s does not exist', async (path) => {
  fakeServer({ 'GET /api/auth/me': noContent })
  openPage(path)

  expect(await screen.findByRole('heading', { name: 'This auction does not exist' })).toBeInTheDocument()
})

it('has a page for addresses that do not exist', async () => {
  fakeServer({ 'GET /api/auth/me': noContent })
  openPage('/nothing/here')

  expect(await screen.findByRole('heading', { name: 'This page does not exist' })).toBeInTheDocument()
})

it('says so when the auction was deleted while the page was open', async () => {
  const server = fakeServer({
    'GET /api/auth/me': noContent,
    [ROOM]: () => Response.json(auctionWith()),
    [HISTORY]: () => Response.json({ bids: [], nextBefore: null }),
  })
  server.live.reachable = false
  openPage('/auctions/42')
  await screen.findByRole('heading', { name: 'Old camera' })

  server.handlers[ROOM] = () => new Response(null, { status: 404 })

  const missing = { name: 'This auction does not exist' }
  expect(await screen.findByRole('heading', missing, { timeout: 4000 })).toBeInTheDocument()
})

describe('live', () => {
  function openRoom(prepare: (server: ReturnType<typeof fakeServer>) => void = () => {}) {
    const server = fakeServer({
      'GET /api/auth/me': () => Response.json(ana),
      [ROOM]: () => Response.json(auctionWith()),
      [HISTORY]: () => Response.json({ bids: [historyEntry()], nextBefore: null }),
    })
    prepare(server)
    const router = openPage('/auctions/42')
    const loads = () => server.requests.filter((request) => request.path === '/api/auctions/42').length
    return { server, live: server.live, router, loads }
  }

  const price = () => screen.getByLabelText('Current price')
  const isLive = () => screen.findByText('Live')
  const wait = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms))

  it('shows the bid of somebody else at once, without asking the server', async () => {
    const { live, loads } = openRoom()
    await isLive()
    await waitFor(() => expect(loads()).toBe(2)) // once for speed, once after the confirmation

    live.push(bidPlaced({ bidderName: 'Cem', amountCents: 25_000 }))

    await waitFor(() => expect(price()).toHaveTextContent('€250'))
    expect(await (await history()).findByText('Cem')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Bid €255' })).toBeEnabled()
    expect(loads()).toBe(2)
    expect(live.addresses).toEqual([`ws://${location.host}/ws`])
  })

  it('shows the winner at once', async () => {
    const { live } = openRoom()
    await isLive()

    live.push(auctionClosed({ winnerId: ana.id, winnerName: ana.displayName }))

    expect(await screen.findByText('You won this auction.')).toBeInTheDocument()
    expect(screen.queryByText('Live')).not.toBeInTheDocument()
  })

  it('loads the auction again after the subscription is confirmed, even if the first answer is still on its way', async () => {
    let answerFirst: (response: Response) => void = () => {}
    const { server, live, loads } = openRoom((room) => {
      room.live.holdReceipts = true
      room.handlers[ROOM] = () => new Promise((resolve) => (answerFirst = resolve))
    })
    await waitFor(() => expect(live.subscriptions).toHaveLength(1))
    expect(loads()).toBe(1)

    // Somebody bids after the server wrote the first answer and before the subscription works.
    server.handlers[ROOM] = () => Response.json(auctionWith({ version: 2, currentPriceCents: 30_000 }))
    live.confirmAll()
    answerFirst(Response.json(auctionWith()))

    await waitFor(() => expect(price()).toHaveTextContent('€300'))
    expect(loads()).toBe(2)
  })

  it('loads the auction again when an event got lost', async () => {
    const { server, live, loads } = openRoom()
    await isLive()
    await waitFor(() => expect(loads()).toBe(2))
    server.handlers[HISTORY] = () =>
      Response.json({
        bids: [3, 2, 1].map((id) => historyEntry({ bidId: id, version: id, bidderName: `Bidder ${id}` })),
        nextBefore: null,
      })
    server.handlers[ROOM] = () => Response.json(auctionWith({ version: 3 }))

    live.push(bidPlaced({ version: 3, bidId: 3 }))

    expect(await (await history()).findByText('Bidder 2', {}, { timeout: 4000 })).toBeInTheDocument()
    expect(loads()).toBe(3)
  })

  it('does not load again when two events only came in the wrong order', async () => {
    const { live, loads } = openRoom()
    await isLive()
    await waitFor(() => expect(loads()).toBe(2))

    live.push(bidPlaced({ version: 3, bidId: 3, amountCents: 30_000 }))
    live.push(bidPlaced({ version: 2, bidId: 2, amountCents: 20_000 }))

    await waitFor(async () => expect((await history()).getAllByRole('listitem')).toHaveLength(3))
    expect(price()).toHaveTextContent('€300')
    await wait(2200)
    expect(loads()).toBe(2)
  })

  it('recovers alone after the connection was lost, and does not offer a bid meanwhile', async () => {
    const { server, live } = openRoom()
    await isLive()

    live.breakDown()
    server.handlers[ROOM] = noConnection
    server.handlers[HISTORY] = noConnection

    expect(await screen.findByText('Reconnecting…', { selector: 'p' })).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: 'Reconnecting…' }, { timeout: 4000 })).toBeDisabled()
    expect(await screen.findByRole('alert', {}, { timeout: 4000 })).toHaveTextContent('Connection lost')

    live.reachable = true
    server.handlers[ROOM] = () => Response.json(auctionWith({ version: 9, currentPriceCents: 90_000, minimumNextCents: 90_500 }))
    server.handlers[HISTORY] = () => Response.json({ bids: [historyEntry({ version: 9 })], nextBefore: null })

    expect(await screen.findByText('Live', {}, { timeout: 5000 })).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: 'Bid €905' })).toBeEnabled()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  }, 12_000)

  it('does not offer a bid while the server neither answers nor refuses', async () => {
    const { server, live } = openRoom()
    await isLive()
    await screen.findByRole('button', { name: 'Bid €105' })

    server.handlers[ROOM] = () => new Promise(() => {})
    live.breakDown()
    expect(await screen.findByRole('button', { name: 'Reconnecting…' })).toBeDisabled()

    live.reachable = true // events come again, but nobody knows what happened in between
    expect(await screen.findByText('Live', {}, { timeout: 4000 })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Reconnecting…' })).toBeDisabled()
  })

  it('still lets people bid when only the live connection is blocked', async () => {
    const { live } = openRoom((room) => (room.live.reachable = false))

    expect(await screen.findByText('Reconnecting…', { selector: 'p' })).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: 'Bid €105' })).toBeEnabled()
    expect(live.subscriptions).toHaveLength(0)
  })

  it('notices at once when the computer goes offline', async () => {
    const { live } = openRoom()
    await isLive()
    live.reachable = false

    window.dispatchEvent(new Event('offline'))

    expect(await screen.findByText('Reconnecting…', { selector: 'p' })).toBeInTheDocument()
  })

  it('does not show a remembered price when the person comes back later', async () => {
    const { server, router } = openRoom()
    await isLive()
    await router.navigate('/nothing/here')
    await screen.findByRole('heading', { name: 'This page does not exist' })
    server.handlers[ROOM] = () => new Promise(() => {})

    await router.navigate('/auctions/42')

    expect(await screen.findByText('Loading…')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Bid €105' })).not.toBeInTheDocument()
  })

  it('stops listening when the person leaves the room', async () => {
    const { live, router } = openRoom()
    await isLive()

    await router.navigate('/nothing/here')

    await waitFor(() => expect(live.subscriptions).toHaveLength(0))
  })
})
