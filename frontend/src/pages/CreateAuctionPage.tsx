import { type FormEvent, useState } from 'react'
import { useNavigate } from 'react-router'
import { ApiError, isTooMany } from '../api/client'
import { useCreateAuction } from '../api/queries'
import { LotPicture } from '../auctions/LotPicture'
import { PICTURE_KEYS } from '../auctions/pictures'
import { LoginGate } from '../auth/LoginGate'
import { parseEuros } from '../lib/money'
import { serverNow } from '../lib/serverClock'

const MINUTE = 60_000
const LENGTHS = [
  { label: '5 minutes', ms: 5 * MINUTE },
  { label: '30 minutes', ms: 30 * MINUTE },
  { label: '2 hours', ms: 120 * MINUTE },
  { label: '1 day', ms: 24 * 60 * MINUTE },
  { label: '3 days', ms: 3 * 24 * 60 * MINUTE },
]

export function CreateAuctionPage() {
  return (
    <LoginGate reason="You need a name to sell something.">
      <CreateAuctionForm />
    </LoginGate>
  )
}

function CreateAuctionForm() {
  const navigate = useNavigate()
  const create = useCreateAuction()
  const [mistake, setMistake] = useState<string | null>(null)

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    const text = (name: string) => String(form.get(name) ?? '')

    const startPriceCents = parseEuros(text('startPrice'))
    const minIncrementCents = parseEuros(text('minIncrement'))
    if (!startPriceCents) return setMistake('Write the start price like 1000 or 1000.50.')
    if (!minIncrementCents) return setMistake('Write the smallest raise like 5 or 0.50.')
    setMistake(null)

    // The field gives a local time without a zone. Date reads it as local time, toISOString makes it UTC.
    const startsAt = text('startsAt') ? new Date(text('startsAt')) : null
    const endsAt = new Date((startsAt?.getTime() ?? serverNow()) + Number(text('length')))
    create.mutate(
      {
        title: text('title'),
        imageKey: text('imageKey'),
        startPriceCents,
        minIncrementCents,
        startsAt: startsAt?.toISOString() ?? null,
        endsAt: endsAt.toISOString(),
      },
      { onSuccess: (auction) => navigate(`/auctions/${auction.id}`) },
    )
  }

  const problem = mistake ?? (create.error && createProblem(create.error))

  return (
    <form onSubmit={submit} className="max-w-2xl space-y-6">
      <title>Sell · Live Auction</title>
      <h1 className="text-3xl">Sell something</h1>

      <label className="block">
        <span className="font-semibold">What are you selling?</span>
        <input name="title" required maxLength={120} autoComplete="off" className="field" />
      </label>

      <fieldset>
        <legend className="font-semibold">Picture</legend>
        <div className="mt-2 grid grid-cols-4 gap-3">
          {PICTURE_KEYS.map((key, index) => (
            <label key={key} className="cursor-pointer">
              <input
                type="radio"
                name="imageKey"
                value={key}
                aria-label={key}
                defaultChecked={index === 0}
                className="peer sr-only"
              />
              <LotPicture
                imageKey={key}
                className="aspect-[4/3] w-full rounded peer-checked:outline-4 peer-checked:outline-offset-2 peer-checked:outline-board peer-focus-visible:outline-4 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-brass"
              />
            </label>
          ))}
        </div>
      </fieldset>

      <div className="grid gap-6 sm:grid-cols-2">
        <label className="block">
          <span className="font-semibold">Start price</span>
          <input name="startPrice" required inputMode="decimal" autoComplete="off" placeholder="€" className="field" />
        </label>
        <label className="block">
          <span className="font-semibold">Smallest raise</span>
          <input name="minIncrement" required inputMode="decimal" autoComplete="off" placeholder="€" className="field" />
        </label>
        <label className="block">
          <span className="font-semibold">How long?</span>
          <select name="length" defaultValue={LENGTHS[1].ms} className="field">
            {LENGTHS.map(({ label, ms }) => (
              <option key={label} value={ms}>
                {label}
              </option>
            ))}
          </select>
        </label>
        <div>
          <label htmlFor="starts-at" className="font-semibold">
            Start time (optional)
          </label>
          <input id="starts-at" name="startsAt" type="datetime-local" aria-describedby="starts-at-help" className="field" />
          <p id="starts-at-help" className="mt-1 text-sm text-muted">
            Empty means it starts now.
          </p>
        </div>
      </div>

      {problem && (
        <p role="alert" className="font-semibold text-lose">
          {problem}
        </p>
      )}
      <button type="submit" className="button-primary px-6 py-3 text-lg" disabled={create.isPending}>
        {create.isPending ? 'Starting…' : 'Start the auction'}
      </button>
    </form>
  )
}

function createProblem(error: Error): string {
  if (isTooMany(error)) return 'You started many auctions. Wait ten minutes, then try again.'
  if (!(error instanceof ApiError)) {
    return 'No answer from the server. Look at the auction list first: your auction may already be there.'
  }
  const detail = (error.body as { detail?: unknown } | null)?.detail
  if (error.status === 400 && typeof detail === 'string') return detail
  return 'The auction could not be created. Try again.'
}
