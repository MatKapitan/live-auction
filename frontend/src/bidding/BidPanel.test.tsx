import { onlineManager, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createQueryClient } from '../api/queryClient'
import type { Auction, Me } from '../api/types'
import { BidPanel } from './BidPanel'

const ana: Me = { id: 7, displayName: 'Demo bidder 7', role: 'DEMO' }

const auction: Auction = {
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
  startsAt: '2020-01-01T00:00:00Z',
  endsAt: '2099-01-01T00:00:00Z',
  version: 1,
  serverTime: '2027-03-01T17:00:00Z',
}

const sentBids: { amountCents: number; clientBidId: string }[] = []
let answers: (() => Promise<Response>)[] = []

const accepted = (version: number) => async () =>
  Response.json({ bidId: 1, auctionId: 42, amountCents: 10_500, version }, { status: 201 })
const rejected = (reason: string, minimumNextCents: number) => async () =>
  Response.json({ reason, minimumNextCents }, { status: 409 })
const status = (code: number) => async () => new Response(null, { status: code })
const noAnswer = async () => {
  throw new TypeError('Failed to fetch')
}

beforeEach(() => {
  sentBids.length = 0
  answers = []
  document.cookie = 'XSRF-TOKEN=token; path=/'
  vi.stubGlobal('fetch', async (path: string, init?: RequestInit) => {
    if (path !== '/api/auctions/42/bids' || init?.method !== 'POST') return new Response(null, { status: 204 })
    sentBids.push(JSON.parse(String(init.body)))
    const next = answers.shift()
    if (!next) throw new Error('The test did not expect another bid')
    return next()
  })
})

afterEach(() => onlineManager.setOnline(true))

function show(changes: Partial<Auction> = {}, me: Me | null = ana) {
  const client = createQueryClient({ retryDelay: 1 })
  const tree = (a: Auction) => (
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <BidPanel auction={a} me={me} offline={false} />
      </MemoryRouter>
    </QueryClientProvider>
  )
  const view = render(tree({ ...auction, ...changes }))
  return { update: (more: Partial<Auction>) => view.rerender(tree({ ...auction, ...changes, ...more })) }
}

const bidButton = () => screen.getByRole('button', { name: 'Bid €105' })
const message = () => screen.getByRole('status')

it('offers the next valid amount and sends exactly that', async () => {
  answers = [accepted(2)]
  show()

  await userEvent.click(bidButton())

  await waitFor(() => expect(message()).toHaveTextContent('Your bid of €105 was accepted.'))
  expect(sentBids).toEqual([{ amountCents: 10_500, clientBidId: expect.any(String) }])
})

it('says only "Sending…" until the server has answered', async () => {
  let answer: (response: Response) => void = () => {}
  answers = [() => new Promise((resolve) => (answer = resolve))]
  show()

  await userEvent.click(bidButton())

  expect(screen.getByRole('button', { name: 'Sending…' })).toBeDisabled()
  expect(message()).toBeEmptyDOMElement()
  answer(await accepted(2)())
  await waitFor(() => expect(message()).toHaveTextContent('accepted'))
})

it('explains why a bid was rejected', async () => {
  answers = [rejected('BELOW_MINIMUM', 11_000)]
  show()

  await userEvent.click(bidButton())

  await waitFor(() => expect(message()).toHaveTextContent('The next bid must be at least €110.'))
})

it('repeats the same bid when the answer got lost, and also when the person clicks again', async () => {
  answers = [noAnswer, noAnswer, noAnswer, accepted(2)]
  show()

  await userEvent.click(bidButton())
  await waitFor(() => expect(message()).toHaveTextContent('it will not count twice'))
  await userEvent.click(bidButton())
  await waitFor(() => expect(message()).toHaveTextContent('accepted'))

  expect(sentBids).toHaveLength(4)
  expect(new Set(sentBids.map((bid) => bid.clientBidId)).size).toBe(1)
})

it('uses a new id after a clear answer', async () => {
  answers = [rejected('BELOW_MINIMUM', 10_500), accepted(3)]
  show()

  await userEvent.click(bidButton())
  await waitFor(() => expect(message()).toHaveTextContent('Somebody was faster'))
  await userEvent.click(bidButton())
  await waitFor(() => expect(message()).toHaveTextContent('accepted'))

  expect(sentBids[0].clientBidId).not.toBe(sentBids[1].clientBidId)
})

it('does not repeat a bid that the server refused to read', async () => {
  answers = [status(401)]
  show()

  await userEvent.click(bidButton())

  await waitFor(() => expect(message()).toHaveTextContent('You are logged out'))
  expect(sentBids).toHaveLength(1)
})

it('asks to slow down when there were too many bids, and does not repeat the bid', async () => {
  answers = [status(429)]
  show()

  await userEvent.click(bidButton())

  await waitFor(() => expect(message()).toHaveTextContent('That was very fast. Wait a moment, then try again.'))
  expect(sentBids).toHaveLength(1)
})

it('never keeps a bid for later while the computer is offline', async () => {
  answers = [noAnswer, noAnswer, noAnswer]
  onlineManager.setOnline(false)
  show()

  await userEvent.click(bidButton())

  await waitFor(() => expect(message()).toHaveTextContent('No answer from the server'))
  onlineManager.setOnline(true)
  await new Promise((resolve) => setTimeout(resolve, 50))
  expect(sentBids).toHaveLength(3)
})

it('accepts a higher amount', async () => {
  answers = [accepted(2)]
  show()

  await userEvent.type(screen.getByLabelText('Your own amount'), '250,50')
  await userEvent.click(screen.getByRole('button', { name: 'Bid this' }))

  await waitFor(() => expect(sentBids).toMatchObject([{ amountCents: 25_050 }]))
})

it.each([
  ['100', 'The next bid must be at least €105.'],
  ['1.000', 'Write the amount like 1000 or 1000.50.'],
  ['5106', 'The next bid can be at most €5,105.'],
])('does not send the amount "%s"', async (text, explanation) => {
  show()

  await userEvent.type(screen.getByLabelText('Your own amount'), `${text}{Enter}`)

  expect(message()).toHaveTextContent(explanation)
  expect(sentBids).toHaveLength(0)
})

it('tells the leader so, and offers no button', () => {
  show({ currentBidderId: ana.id })

  expect(screen.getByText('You have the highest bid.')).toBeInTheDocument()
  expect(screen.queryByRole('button')).not.toBeInTheDocument()
})

it('does not keep saying "accepted" after somebody bid more', async () => {
  answers = [accepted(2)]
  const { update } = show()
  await userEvent.click(bidButton())
  await waitFor(() => expect(message()).toHaveTextContent('accepted'))

  update({ version: 3, currentBidderId: 8, currentPriceCents: 11_000, minimumNextCents: 11_500 })

  expect(message()).toHaveTextContent('You were outbid.')
  expect(screen.getByRole('button', { name: 'Bid €115' })).toBeEnabled()
})

it('lets a visitor in with one click', () => {
  show({}, null)

  expect(screen.getByRole('button', { name: 'Enter as demo bidder' })).toBeEnabled()
  expect(screen.queryByRole('button', { name: /^Bid/ })).not.toBeInTheDocument()
})

it('does not let the seller bid', () => {
  show({ sellerId: ana.id })

  expect(screen.getByText('This is your auction. You can watch, but not bid.')).toBeInTheDocument()
  expect(screen.queryByRole('button')).not.toBeInTheDocument()
})

it('blocks the button when the time is up but the server has not closed yet', () => {
  show({ endsAt: '2020-01-02T00:00:00Z' })

  expect(screen.getByRole('button', { name: 'Closing…' })).toBeDisabled()
})

it.each([
  ['the winner', { currentBidderId: 7 }, 'You won this auction.'],
  ['the others', { currentBidderId: 8 }, 'Demo bidder 8 won this auction.'],
  ['everybody when nobody bid', { currentBidderId: null, currentBidderName: null }, 'It ended without a bid.'],
])('shows the result to %s', (_, changes, text) => {
  show({ status: 'CLOSED', ...changes })

  expect(screen.getByText(text)).toBeInTheDocument()
  expect(screen.queryByRole('button')).not.toBeInTheDocument()
})
