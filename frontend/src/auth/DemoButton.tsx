import { isTooMany } from '../api/client'
import { useEnterAsDemoBidder } from '../api/queries'

/** Visitors can bid after one click, without registering. */
export function DemoButton({ className = 'button-primary' }: { className?: string }) {
  const enter = useEnterAsDemoBidder()
  return (
    <>
      <button type="button" className={className} disabled={enter.isPending} onClick={() => enter.mutate()}>
        {enter.isPending ? 'One moment…' : 'Enter as demo bidder'}
      </button>
      {enter.isError && (
        <p role="alert" className="mt-2 text-sm">
          {isTooMany(enter.error)
            ? 'Too many attempts. Wait a minute, then try again.'
            : 'That did not work. Check your connection and try again.'}
        </p>
      )}
    </>
  )
}
