import { Link, NavLink, Outlet } from 'react-router'
import { useLogout, useMe } from '../api/queries'
import { DemoButton } from '../auth/DemoButton'
import { LoginLink } from '../auth/LoginLink'

const navLink = ({ isActive }: { isActive: boolean }) =>
  `py-1 ${isActive ? 'border-b-2 border-ink font-bold' : 'text-muted hover:text-ink'}`

export function Layout() {
  const { data: me, isPending } = useMe()
  const logout = useLogout()

  return (
    <div className="mx-auto max-w-6xl px-4 pb-16 sm:px-6">
      <header className="flex flex-wrap items-center gap-x-4 gap-y-3 border-b border-line py-4">
        <Link to="/" className="figures text-xl tracking-tight">
          Live Auction
        </Link>
        <nav className="order-last flex w-full gap-6 sm:order-none sm:ml-4 sm:w-auto">
          <NavLink to="/" end className={navLink}>
            Auctions
          </NavLink>
          <NavLink to="/sell" className={navLink}>
            Sell
          </NavLink>
          <NavLink to="/my-bids" className={navLink}>
            My bids
          </NavLink>
        </nav>
        <div className="ml-auto flex min-h-10 items-center gap-4">
          {me && (
            <>
              <span className="font-semibold">{me.displayName}</span>
              <button
                type="button"
                className="cursor-pointer text-muted underline hover:text-ink"
                disabled={logout.isPending}
                onClick={() => logout.mutate()}
              >
                Log out
              </button>
            </>
          )}
          {!me && !isPending && (
            <>
              <LoginLink>Log in</LoginLink>
              <div>
                <DemoButton />
              </div>
            </>
          )}
        </div>
      </header>
      <main className="pt-8">
        <Outlet />
      </main>
    </div>
  )
}
