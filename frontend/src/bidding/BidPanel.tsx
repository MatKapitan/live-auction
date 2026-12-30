import { type FormEvent, useState } from 'react'
import type { Auction, Me } from '../api/types'
import { phaseOf } from '../auctions/phase'
import { DemoButton } from '../auth/DemoButton'
import { LoginLink } from '../auth/LoginLink'
import { formatEuros, parseEuros } from '../lib/money'
import { useServerNow } from '../lib/serverClock'
import { failureMessage, rejectMessage } from './messages'
import type { BidAnswer } from './placeBid'
import { useBid } from './useBid'

/**
 * Everything a person can do in the auction room, or the reason why there is nothing to do.
 *
 * @param offline the server cannot be reached at all, so the price may be old
 */
export function BidPanel({ auction, me, offline }: { auction: Auction; me: Me | null; offline: boolean }) {
  const phase = phaseOf(auction, useServerNow())

  if (phase === 'closed') return <p className="text-lg font-semibold">{resultText(auction, me)}</p>
  if (phase === 'scheduled') return <p>You can bid as soon as the auction starts.</p>
  if (phase === 'starting') return <p>Starting…</p>
  if (!me) {
    return (
      <div>
        <DemoButton className="button-bid" />
        <p className="mt-3 text-sm text-board-text">
          No registration needed. Or <LoginLink>log in</LoginLink>.
        </p>
      </div>
    )
  }
  if (auction.sellerId === me.id) return <p>This is your auction. You can watch, but not bid.</p>
  return <BidForm auction={auction} me={me} timeIsUp={phase === 'closing'} offline={offline} />
}

type BidFormProps = { auction: Auction; me: Me; timeIsUp: boolean; offline: boolean }

function BidForm({ auction, me, timeIsUp, offline }: BidFormProps) {
  const bid = useBid(auction.id)
  const [ownAmount, setOwnAmount] = useState('')
  const [mistake, setMistake] = useState<string | null>(null)
  const leading = auction.currentBidderId === me.id
  const blocked = bid.isPending || timeIsUp || offline

  function send(amountCents: number) {
    setMistake(null)
    bid.mutate(amountCents, { onSuccess: (answer) => answer.accepted && setOwnAmount('') })
  }

  function sendOwnAmount(event: FormEvent) {
    event.preventDefault()
    if (blocked) return
    const amountCents = parseEuros(ownAmount)
    const problem = problemWith(amountCents, auction)
    if (amountCents === null || problem) setMistake(problem)
    else send(amountCents)
  }

  return (
    <div>
      {leading ? (
        <p className="text-lg font-semibold text-brass">You have the highest bid.</p>
      ) : (
        <>
          <button
            type="button"
            className="button-bid"
            disabled={blocked}
            onClick={() => send(auction.minimumNextCents)}
          >
            {buttonText(bid.isPending, timeIsUp, offline, auction.minimumNextCents)}
          </button>
          <form onSubmit={sendOwnAmount} className="mt-4">
            <label htmlFor="own-amount" className="text-sm text-board-text">
              Your own amount
            </label>
            <div className="mt-1 flex gap-2">
              <input
                id="own-amount"
                inputMode="decimal"
                autoComplete="off"
                enterKeyHint="send"
                placeholder={formatEuros(auction.minimumNextCents + auction.minIncrementCents)}
                value={ownAmount}
                onChange={(event) => setOwnAmount(event.target.value)}
                className="min-w-0 flex-1 rounded border border-board-line bg-board-deep px-3 py-2 tabular-nums placeholder:text-board-text/70"
              />
              <button type="submit" className="button-board" disabled={blocked || ownAmount.trim() === ''}>
                Bid this
              </button>
            </div>
          </form>
        </>
      )}
      <p role="status" className="mt-3 min-h-12 text-sm">
        {mistake ?? answerText(bid.isPending, bid.error, bid.data, auction, leading)}
      </p>
    </div>
  )
}

function buttonText(sending: boolean, timeIsUp: boolean, offline: boolean, amountCents: number): string {
  if (sending) return 'Sending…'
  if (offline) return 'Reconnecting…'
  return timeIsUp ? 'Closing…' : `Bid ${formatEuros(amountCents)}`
}

function problemWith(amountCents: number | null, { minimumNextCents, maximumNextCents }: Auction): string | null {
  if (amountCents === null) return 'Write the amount like 1000 or 1000.50.'
  if (amountCents < minimumNextCents) return `The next bid must be at least ${formatEuros(minimumNextCents)}.`
  if (amountCents > maximumNextCents) return `The next bid can be at most ${formatEuros(maximumNextCents)}.`
  return null
}

/** Never guesses: before the server answers, there is nothing to say. */
function answerText(
  sending: boolean,
  error: Error | null,
  answer: BidAnswer | undefined,
  auction: Auction,
  leading: boolean,
): string | null {
  if (sending) return null
  if (error) return failureMessage(error)
  if (!answer) return null
  if (!answer.accepted) return leading ? null : rejectMessage(answer.reason, answer.minimumNextCents)
  if (auction.version > answer.version && !leading) return 'You were outbid.'
  return `Your bid of ${formatEuros(answer.amountCents)} was accepted.`
}

function resultText(auction: Auction, me: Me | null): string {
  if (auction.currentBidderId === null) return 'It ended without a bid.'
  if (auction.currentBidderId === me?.id) return 'You won this auction.'
  return `${auction.currentBidderName} won this auction.`
}
