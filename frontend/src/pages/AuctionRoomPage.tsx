import { useParams } from 'react-router'
import { ApiError } from '../api/client'
import { useMe } from '../api/queries'
import type { Auction, Me } from '../api/types'
import { LotPicture } from '../auctions/LotPicture'
import { TimeLeft } from '../auctions/TimeLeft'
import { BidPanel } from '../bidding/BidPanel'
import { ConnectionLost, Notice } from '../layout/Notice'
import { formatEuros } from '../lib/money'
import type { Room } from '../live/room'
import { type Connection, useRoom } from '../live/useRoom'
import { NotFoundPage } from './NotFoundPage'

export function AuctionRoomPage() {
  const id = Number(useParams().id)
  return Number.isSafeInteger(id) && id > 0 ? <AuctionRoom key={id} id={id} /> : <NotFoundPage thing="auction" />
}

function AuctionRoom({ id }: { id: number }) {
  const { room, error, connection, olderBids } = useRoom(id)
  const { data: me = null, isPending: loginUnknown } = useMe()

  if (error instanceof ApiError && error.status === 404) return <NotFoundPage thing="auction" />
  if (!room) {
    if (error) return <Notice title="The auction does not load">Trying again every few seconds…</Notice>
    return <p className="text-muted">Loading…</p>
  }
  const { auction } = room
  const offline = error !== null && connection !== 'live'

  return (
    <>
      <title>{`${formatEuros(auction.currentPriceCents)} · ${auction.title}`}</title>
      {error && <ConnectionLost />}
      <div className="grid items-start gap-6 lg:grid-cols-[1fr_24rem] lg:gap-10">
        <div className="contents lg:block">
          <section className="order-1">
            <LotPicture imageKey={auction.imageKey} className="aspect-[5/2] w-full rounded sm:aspect-[2/1]" />
            <h1 className="mt-5 text-3xl break-words sm:text-4xl">{auction.title}</h1>
            <p className="mt-2 text-muted">
              Sold by {auction.sellerId === me?.id ? 'you' : auction.sellerName}. Every bid must be at least{' '}
              {formatEuros(auction.minIncrementCents)} higher.
            </p>
          </section>
          <BidHistory room={room} me={me} loadOlder={olderBids.mutate} isLoadingOlder={olderBids.isPending} />
        </div>
        <PriceBoard
          auction={auction}
          me={me}
          loginUnknown={loginUnknown}
          connection={connection}
          offline={offline}
        />
      </div>
    </>
  )
}

type PriceBoardProps = {
  auction: Auction
  me: Me | null
  loginUnknown: boolean
  connection: Connection
  offline: boolean
}

function PriceBoard({ auction, me, loginUnknown, connection, offline }: PriceBoardProps) {
  return (
    <section className="order-2 rounded bg-board p-6 text-white relative lg:sticky lg:top-6">
      {auction.status !== 'CLOSED' && <ConnectionStatus connection={connection} />}
      <dl>
        <dt id="price-label" className="text-board-text">
          {auction.status === 'CLOSED' ? 'Final price' : 'Current price'}
        </dt>
        <dd
          key={auction.currentPriceCents}
          aria-labelledby="price-label"
          className="figures -mx-2 animate-price rounded px-2 text-5xl leading-tight sm:text-6xl"
        >
          {formatEuros(auction.currentPriceCents)}
        </dd>
        <dt className="sr-only">Highest bidder</dt>
        <dd className="mt-1 min-h-6 text-board-text">{leaderText(auction, me)}</dd>
        <dt className="mt-5 text-board-text">Time left</dt>
        <dd className="figures text-3xl">
          <TimeLeft auction={auction} urgentClass="text-ember" />
        </dd>
      </dl>
      <div className="mt-6 border-t border-board-line pt-6">
        {!loginUnknown && <BidPanel auction={auction} me={me} offline={offline} />}
      </div>
    </section>
  )
}

/** Quiet while everything works. "Connecting" is over in a moment, so it needs no text. */
function ConnectionStatus({ connection }: { connection: Connection }) {
  if (connection === 'connecting') return null
  const live = connection === 'live'
  return (
    <p className="absolute top-6 right-6 flex items-center gap-2 text-sm text-board-text">
      <span aria-hidden className={`size-2 rounded-full ${live ? 'bg-brass' : 'animate-pulse bg-ember'}`} />
      {live ? 'Live' : 'Reconnecting…'}
    </p>
  )
}

function leaderText(auction: Auction, me: Me | null): string {
  if (auction.currentBidderId === null) return 'No bids yet'
  return auction.currentBidderId === me?.id ? 'Bid by you' : `Bid by ${auction.currentBidderName}`
}

const clockTime = new Intl.DateTimeFormat(undefined, { timeStyle: 'medium' })

type BidHistoryProps = {
  room: Room
  me: Me | null
  loadOlder: (before: number) => void
  isLoadingOlder: boolean
}

function BidHistory({ room: { bids, nextBefore }, me, loadOlder, isLoadingOlder }: BidHistoryProps) {
  return (
    <section className="order-3 lg:mt-10">
      <h2 id="history-title" className="text-xl">
        Bid history
      </h2>
      {bids.length === 0 && <p className="mt-3 text-muted">No bids yet. The first one can be yours.</p>}
      {bids.length > 0 && (
        <ol aria-labelledby="history-title" className="mt-3">
          {bids.map((bid) => (
            <li key={bid.bidId} className="flex items-baseline gap-4 border-b border-line py-2.5">
              <span className="figures w-32 shrink-0">{formatEuros(bid.amountCents)}</span>
              <span className={`min-w-0 flex-1 truncate ${bid.bidderId === me?.id ? 'font-bold' : ''}`}>
                {bid.bidderId === me?.id ? 'You' : bid.bidderName}
              </span>
              <time dateTime={bid.placedAt} className="text-sm text-muted tabular-nums">
                {clockTime.format(new Date(bid.placedAt))}
              </time>
            </li>
          ))}
        </ol>
      )}
      {nextBefore !== null && (
        <button
          type="button"
          className="mt-4 cursor-pointer font-semibold underline disabled:text-muted"
          disabled={isLoadingOlder}
          onClick={() => loadOlder(nextBefore)}
        >
          Show older bids
        </button>
      )}
    </section>
  )
}
