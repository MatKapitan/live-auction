import { screen, waitFor } from '@testing-library/react'
import { expect, it } from 'vitest'
import { auctionWith, fakeServer, noConnection, noContent, openPage } from '../test/fakeServer'

const OPEN = 'GET /api/auctions?status=OPEN'
const SCHEDULED = 'GET /api/auctions?status=SCHEDULED'

it('shows open auctions with price and time left, and links to the room', async () => {
  fakeServer({
    'GET /api/auth/me': noContent,
    [OPEN]: () => Response.json([auctionWith({ currentPriceCents: 12_050 })]),
    [SCHEDULED]: () => Response.json([]),
  })
  openPage('/')

  const link = await screen.findByRole('link', { name: /Old camera/ })

  expect(link).toHaveAttribute('href', '/auctions/42')
  expect(link).toHaveTextContent('€120.50')
  expect(link).toHaveTextContent(/1h 00m|59:\d\d/)
  expect(screen.queryByText('Starting soon')).not.toBeInTheDocument()
})

it('shows auctions that start later in their own section', async () => {
  fakeServer({
    'GET /api/auth/me': noContent,
    [OPEN]: () => Response.json([]),
    [SCHEDULED]: () => Response.json([auctionWith({ status: 'SCHEDULED', currentBidderId: null })]),
  })
  openPage('/')

  expect(await screen.findByRole('heading', { name: 'Starting soon' })).toBeInTheDocument()
  expect(screen.getByRole('link', { name: /Old camera/ })).toBeInTheDocument()
})

it('invites to sell something when nothing is open', async () => {
  fakeServer({
    'GET /api/auth/me': noContent,
    [OPEN]: () => Response.json([]),
    [SCHEDULED]: () => Response.json([]),
  })
  openPage('/')

  expect(await screen.findByText('No auction is open right now.')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Start one yourself' })).toHaveAttribute('href', '/sell')
})

it('keeps the auctions on the screen when the server stops answering, and says that they may be old', async () => {
  const server = fakeServer({
    'GET /api/auth/me': noContent,
    [OPEN]: () => Response.json([auctionWith()]),
    [SCHEDULED]: () => Response.json([]),
  })
  openPage('/')
  await screen.findByRole('link', { name: /Old camera/ })
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()

  server.handlers[OPEN] = noConnection

  await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('Connection lost'), { timeout: 4000 })
  expect(screen.getByRole('link', { name: /Old camera/ })).toBeInTheDocument()
})
