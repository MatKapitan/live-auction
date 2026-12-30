import type { ReactNode } from 'react'

/** A calm box for "nothing here", "please log in" and "something went wrong". */
export function Notice({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="max-w-xl rounded border border-line bg-card p-6">
      <h1 className="text-2xl">{title}</h1>
      <div className="mt-3 space-y-4">{children}</div>
    </section>
  )
}

/** Shown while the last answer is still on the screen but the next one does not come. */
export function ConnectionLost() {
  return (
    <p role="alert" className="mb-4 rounded bg-lose px-4 py-2 font-semibold text-white">
      Connection lost. The prices may be old. Trying again…
    </p>
  )
}
