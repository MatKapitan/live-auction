import type { Auction } from '../api/types'
import { useServerNow } from '../lib/serverClock'
import { formatTimeLeft } from '../lib/time'
import { phaseOf } from './phase'

const LAST_MINUTE_MS = 60_000

/** The countdown. The server owns the end time, the browser only draws it. */
export function TimeLeft({ auction, urgentClass }: { auction: Auction; urgentClass: string }) {
  const now = useServerNow()
  const left = Date.parse(auction.endsAt) - now

  switch (phaseOf(auction, now)) {
    case 'scheduled':
      return <span>Starts in {formatTimeLeft(Date.parse(auction.startsAt) - now)}</span>
    case 'starting':
      return <span>Starting…</span>
    case 'open':
      return <span className={left < LAST_MINUTE_MS ? urgentClass : undefined}>{formatTimeLeft(left)}</span>
    case 'closing':
      return <span>Closing…</span>
    case 'closed':
      return <span>Ended</span>
  }
}
