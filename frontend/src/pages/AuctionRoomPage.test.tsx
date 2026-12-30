import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, it } from 'vitest'
import { ana, auctionWith, fakeServer, historyEntry, noContent, openPage } from '../test/fakeServer'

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

it('loads the last bid into the history even though the auction has already closed', async () => {
  let ended = false
  const first = historyEntry()
  const last = historyEntry({ bidId: 2, bidderId: 9, bidderName: 'Demo bidder 9', amountCents: 20_000, version: 2 })
  fakeServer({
    'GET /api/auth/me': noContent,
    [ROOM]: () =>
      Response.json(
        ended
          ? auctionWith({ status: 'CLOSED', currentPriceCents: 20_000, currentBidderId: 9, currentBidderName: 'Demo bidder 9', version: 3 })
          : auctionWith(),
      ),
    [HISTORY]: () => Response.json({ bids: ended ? [last, first] : [first], nextBefore: null }),
  })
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
