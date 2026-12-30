import { Link } from 'react-router'
import { useMyBids } from '../api/queries'
import type { MyBid } from '../api/types'
import { LotPicture } from '../auctions/LotPicture'
import { LoginGate } from '../auth/LoginGate'
import { ConnectionLost } from '../layout/Notice'
import { formatEuros } from '../lib/money'

const RESULTS: Record<MyBid['result'], { label: string; className: string }> = {
  WINNING: { label: 'You lead', className: 'text-win' },
  LOSING: { label: 'Outbid', className: 'text-lose' },
  WON: { label: 'Won', className: 'text-win' },
  LOST: { label: 'Lost', className: 'text-muted' },
}

export function MyBidsPage() {
  return (
    <LoginGate reason="Your bids appear here after you enter.">
      <MyBids />
    </LoginGate>
  )
}

function MyBids() {
  const { data: bids, isError } = useMyBids()
  return (
    <>
      <title>My bids · Live Auction</title>
      {isError && <ConnectionLost />}
      <h1 className="text-3xl">My bids</h1>
      {bids?.length === 0 && (
        <p className="mt-4">
          <span>You have not bid on anything yet.</span>{' '}
          <Link to="/" className="font-semibold underline">
            See the open auctions
          </Link>
        </p>
      )}
      <ul className="mt-5 space-y-3">
        {bids?.map((bid) => (
          <li key={bid.auctionId}>
            <Link
              to={`/auctions/${bid.auctionId}`}
              className="flex items-center gap-4 overflow-hidden rounded border border-line bg-card pr-4 hover:border-ink"
            >
              <LotPicture imageKey={bid.imageKey} className="h-20 w-24 shrink-0 sm:w-32" />
              <span className="min-w-0 flex-1">
                <span className="block truncate font-bold">{bid.title}</span>
                <span className="text-sm text-muted">Your bid {formatEuros(bid.myHighestCents)}</span>
              </span>
              <span className="text-right">
                <span className="figures block text-xl">{formatEuros(bid.currentPriceCents)}</span>
                <span className={`font-bold ${RESULTS[bid.result].className}`}>{RESULTS[bid.result].label}</span>
              </span>
            </Link>
          </li>
        ))}
      </ul>
    </>
  )
}
