import { fireEvent, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, it } from 'vitest'
import { ana, auctionWith, fakeServer, noContent, openPage, type SentRequest } from '../test/fakeServer'

const HOUR = 3_600_000

function serverWithSeller(answer: (request: SentRequest) => Response = () => Response.json(auctionWith(), { status: 201 })) {
  return fakeServer({
    'GET /api/auth/me': () => Response.json(ana),
    'POST /api/auctions': answer,
    'GET /api/auctions/42': () => Response.json(auctionWith()),
    'GET /api/auctions/42/bids?size=10': () => Response.json({ bids: [], nextBefore: null }),
  })
}

async function fillIn() {
  await userEvent.type(await screen.findByLabelText('What are you selling?'), 'Old camera')
  await userEvent.click(screen.getByRole('radio', { name: 'camera' }))
  await userEvent.type(screen.getByLabelText('Start price'), '99,50')
  await userEvent.type(screen.getByLabelText('Smallest raise'), '5')
  await userEvent.selectOptions(screen.getByLabelText('How long?'), '2 hours')
}

const submit = () => userEvent.click(screen.getByRole('button', { name: 'Start the auction' }))
const sentAuction = (requests: SentRequest[]) => {
  const sent = requests.find(({ method }) => method === 'POST')
  return sent ? JSON.parse(sent.body) : undefined
}

it('starts now when the start time is empty, and opens the auction room', async () => {
  const { requests } = serverWithSeller()
  const router = openPage('/sell')
  await fillIn()

  await submit()

  await waitFor(() => expect(router.state.location.pathname).toBe('/auctions/42'))
  const sent = sentAuction(requests)
  expect(sent).toMatchObject({
    title: 'Old camera',
    imageKey: 'camera',
    startPriceCents: 9_950,
    minIncrementCents: 500,
    startsAt: null,
  })
  expect(Math.abs(Date.parse(sent.endsAt) - (Date.now() + 2 * HOUR))).toBeLessThan(10_000)
})

it('counts the length from the start time when there is one', async () => {
  const { requests } = serverWithSeller()
  openPage('/sell')
  await fillIn()
  const tomorrow = new Date(Date.now() + 24 * HOUR)
  tomorrow.setHours(18, 30, 0, 0)
  const twoDigits = (value: number) => String(value).padStart(2, '0')
  const local = `${tomorrow.getFullYear()}-${twoDigits(tomorrow.getMonth() + 1)}-${twoDigits(tomorrow.getDate())}T18:30`
  fireEvent.change(screen.getByLabelText('Start time (optional)'), { target: { value: local } })

  await submit()

  await waitFor(() => expect(sentAuction(requests)).toBeDefined())
  expect(sentAuction(requests)).toMatchObject({
    startsAt: tomorrow.toISOString(),
    endsAt: new Date(tomorrow.getTime() + 2 * HOUR).toISOString(),
  })
})

it('uses the time of the server when the clock of this computer is wrong', async () => {
  const serverIsBehind = 3 * HOUR
  const headers = { Date: new Date(Date.now() - serverIsBehind).toUTCString() }
  const { requests } = fakeServer({
    'GET /api/auth/me': () => Response.json(ana, { headers }),
    'POST /api/auctions': () => Response.json(auctionWith(), { status: 201, headers }),
  })
  openPage('/sell')
  await fillIn()

  await submit()

  await waitFor(() => expect(sentAuction(requests)).toBeDefined())
  const expected = Date.now() - serverIsBehind + 2 * HOUR
  expect(Math.abs(Date.parse(sentAuction(requests).endsAt) - expected)).toBeLessThan(10_000)
})

it('explains an unclear price and sends nothing', async () => {
  const { requests } = serverWithSeller()
  openPage('/sell')
  await fillIn()
  await userEvent.clear(screen.getByLabelText('Start price'))
  await userEvent.type(screen.getByLabelText('Start price'), '1.000')

  await submit()

  expect(screen.getByRole('alert')).toHaveTextContent('Write the start price like 1000 or 1000.50.')
  expect(sentAuction(requests)).toBeUndefined()
})

it('shows the reason when the server refuses', async () => {
  serverWithSeller(() => Response.json({ detail: 'The auction must end within 7 days' }, { status: 400 }))
  openPage('/sell')
  await fillIn()

  await submit()

  expect(await screen.findByRole('alert')).toHaveTextContent('The auction must end within 7 days')
})

it('explains the limit for new auctions', async () => {
  serverWithSeller(() => new Response(null, { status: 429 }))
  openPage('/sell')
  await fillIn()

  await submit()

  expect(await screen.findByRole('alert')).toHaveTextContent('You started many auctions. Wait ten minutes, then try again.')
})

it('asks visitors to enter first', async () => {
  fakeServer({ 'GET /api/auth/me': noContent })
  openPage('/sell')

  expect(await screen.findByText('You need a name to sell something.')).toBeInTheDocument()
  expect(screen.queryByLabelText('Start price')).not.toBeInTheDocument()
})
