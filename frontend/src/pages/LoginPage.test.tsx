import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, it } from 'vitest'
import { ana, auctionWith, fakeServer, noContent, openPage } from '../test/fakeServer'

function serverWithLogin(loginAnswer: () => Response) {
  let loggedIn = false
  return fakeServer({
    'GET /api/auth/me': () => (loggedIn ? Response.json(ana) : noContent()),
    'POST /api/auth/login': () => {
      const answer = loginAnswer()
      loggedIn = answer.ok
      return answer
    },
    'POST /api/auth/demo': () => Response.json({ username: 'demo-7', password: 'secret' }, { status: 201 }),
    'POST /api/auth/logout': () => {
      loggedIn = false
      return noContent()
    },
    'GET /api/auctions/42': () => Response.json(auctionWith()),
    'GET /api/auctions/42/bids?size=10': () => Response.json({ bids: [], nextBefore: null }),
  })
}

async function logIn() {
  await userEvent.type(await screen.findByLabelText('Email'), 'ana@example.test')
  await userEvent.type(screen.getByLabelText('Password'), 'secret')
  await userEvent.click(screen.getByRole('button', { name: 'Log in' }))
}

it('returns to the auction room after login', async () => {
  serverWithLogin(noContent)
  const router = openPage('/auctions/42')
  await userEvent.click((await screen.findAllByRole('link', { name: /log in/i }))[0])

  await logIn()

  await waitFor(() => expect(router.state.location.pathname).toBe('/auctions/42'))
  expect(await screen.findByText('Demo bidder 7')).toBeInTheDocument()
})

it('says that the password is wrong, but not whether the email exists', async () => {
  serverWithLogin(() => new Response(null, { status: 401 }))
  openPage('/login')

  await logIn()

  expect(await screen.findByRole('alert')).toHaveTextContent('Wrong email or password.')
})

it.each([
  ['the login', async () => logIn(), 'POST /api/auth/login'],
  ['the demo button', async () => userEvent.click((await screen.findAllByRole('button', { name: 'Enter as demo bidder' }))[0]), 'POST /api/auth/demo'],
])('explains when %s was used too often', async (_, act, path) => {
  const { handlers } = serverWithLogin(noContent)
  handlers[path] = () => new Response(null, { status: 429 })
  openPage('/login')

  await act()

  expect(await screen.findByRole('alert')).toHaveTextContent('Too many attempts. Wait a minute, then try again.')
})

it('enters as a demo bidder with one click, and can leave again', async () => {
  const { requests } = serverWithLogin(noContent)
  openPage('/auctions/42')

  await userEvent.click((await screen.findAllByRole('button', { name: 'Enter as demo bidder' }))[0])

  expect(await screen.findByText('Demo bidder 7')).toBeInTheDocument()
  expect(requests.find(({ path }) => path === '/api/auth/login')?.body).toBe('username=demo-7&password=secret')
  await userEvent.click(screen.getByRole('button', { name: 'Log out' }))
  expect((await screen.findAllByRole('button', { name: 'Enter as demo bidder' })).length).toBeGreaterThan(0)
})
