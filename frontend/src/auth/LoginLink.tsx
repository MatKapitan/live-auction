import type { ReactNode } from 'react'
import { Link, useLocation } from 'react-router'

/** Remembers the current page, so the login can come back to it. */
export function LoginLink({ children }: { children: ReactNode }) {
  const { pathname } = useLocation()
  return (
    <Link to="/login" state={{ from: pathname }} className="underline">
      {children}
    </Link>
  )
}
