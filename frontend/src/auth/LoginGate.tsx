import type { ReactNode } from 'react'
import { useMe } from '../api/queries'
import { Notice } from '../layout/Notice'
import { DemoButton } from './DemoButton'
import { LoginLink } from './LoginLink'

/** Shows the page only to logged-in users. The server checks this again for every request. */
export function LoginGate({ reason, children }: { reason: string; children: ReactNode }) {
  const { data: me, isPending } = useMe()
  if (isPending) return null
  if (me) return children
  return (
    <Notice title="Who are you?">
      <p>{reason}</p>
      <DemoButton />
      <p className="text-sm text-muted">
        One click, no registration. Or <LoginLink>log in</LoginLink>.
      </p>
    </Notice>
  )
}
