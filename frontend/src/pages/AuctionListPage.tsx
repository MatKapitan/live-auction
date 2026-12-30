import { Link } from 'react-router'
import { useAuctions } from '../api/queries'
import type { Auction } from '../api/types'
import { LotPicture } from '../auctions/LotPicture'
import { TimeLeft } from '../auctions/TimeLeft'
import { ConnectionLost } from '../layout/Notice'
import { formatEuros } from '../lib/money'

export function AuctionListPage() {
  const open = useAuctions('OPEN')
  const scheduled = useAuctions('SCHEDULED')

  return (
    <>
      <title>Live Auction</title>
      {(open.isError || scheduled.isError) && <ConnectionLost />}
      <h1 className="text-3xl">Open now</h1>
      {open.data && open.data.length > 0 && <Lots auctions={open.data} />}
      {open.data?.length === 0 && (
        <p className="mt-4">
          <span>No auction is open right now.</span>{' '}
          <Link to="/sell" className="font-semibold underline">
            Start one yourself
          </Link>
        </p>
      )}
      {scheduled.data && scheduled.data.length > 0 && (
        <>
          <h2 className="mt-12 text-2xl">Starting soon</h2>
          <Lots auctions={scheduled.data} />
        </>
      )}
    </>
  )
}

function Lots({ auctions }: { auctions: Auction[] }) {
  return (
    <ul className="mt-5 grid gap-5 sm:grid-cols-2 lg:grid-cols-4">
      {auctions.map((auction) => (
        <li key={auction.id}>
          <Link
            to={`/auctions/${auction.id}`}
            className="group block overflow-hidden rounded border border-line bg-card hover:border-ink"
          >
            <LotPicture imageKey={auction.imageKey} className="aspect-[2/1] w-full" />
            <div className="p-4">
              <h3 className="truncate text-lg font-bold group-hover:underline">{auction.title}</h3>
              <div className="mt-2 flex items-baseline justify-between gap-4">
                <span className="figures text-2xl">{formatEuros(auction.currentPriceCents)}</span>
                <span className="text-muted tabular-nums">
                  <TimeLeft auction={auction} urgentClass="font-bold text-lose" />
                </span>
              </div>
            </div>
          </Link>
        </li>
      ))}
    </ul>
  )
}
