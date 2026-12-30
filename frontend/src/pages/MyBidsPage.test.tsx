import { screen } from '@testing-library/react'
import { expect, it } from 'vitest'
import type { MyBid } from '../api/types'
import { ana, fakeServer, noContent, openPage } from '../test/fakeServer'

const myBid: MyBid = {
  auctionId: 42,
  title: 'Old camera',
  imageKey: 'camera',
  myHighestCents: 10_000,
  currentPriceCents: 12_000,
  endsAt: '2099-01-01T00:00:00Z',
  result: 'LOSING',
}

function openWith(bids: MyBid[]) {
  fakeServer({ 'GET /api/auth/me': () => Response.json(ana), 'GET /api/me/bids': () => Response.json(bids) })
  openPage('/my-bids')
}

it.each([
  ['WINNING', 'You lead'],
  ['LOSING', 'Outbid'],
  ['WON', 'Won'],
  ['LOST', 'Lost'],
] as const)('shows %s as "%s"', async (result, label) => {
  openWith([{ ...myBid, result }])

  const row = await screen.findByRole('link', { name: /Old camera/ })

  expect(row).toHaveAttribute('href', '/auctions/42')
  expect(row).toHaveTextContent(label)
  expect(row).toHaveTextContent('Your bid €100')
  expect(row).toHaveTextContent('€120')
})

it('says so when there are no bids yet', async () => {
  openWith([])

  expect(await screen.findByText('You have not bid on anything yet.')).toBeInTheDocument()
})

it('asks visitors to enter first, without asking the server for bids', async () => {
  const { requests } = fakeServer({ 'GET /api/auth/me': noContent })
  openPage('/my-bids')

  expect(await screen.findByText('Your bids appear here after you enter.')).toBeInTheDocument()
  expect(requests.map(({ path }) => path)).not.toContain('/api/me/bids')
})
