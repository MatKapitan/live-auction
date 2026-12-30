import { useEffect, useState } from 'react'

/** The difference between the server's clock and this computer's clock. */
let offsetMs = 0

/** Call this with the serverTime of every answer that has one. */
export function syncServerClock(serverTime: string): void {
  offsetMs = Date.parse(serverTime) - Date.now()
}

/**
 * Every answer has a Date header, but only in whole seconds. It is good enough to notice a wrong clock on
 * a page that has loaded no auction yet.
 */
export function syncRoughly(dateHeader: string | null): void {
  if (dateHeader && Math.abs(Date.parse(dateHeader) - serverNow()) > 2000) syncServerClock(dateHeader)
}

export function serverNow(): number {
  return Date.now() + offsetMs
}

/** The server's time, updated four times a second. For countdowns. */
export function useServerNow(): number {
  const [now, setNow] = useState(serverNow)
  useEffect(() => {
    const timer = setInterval(() => setNow(serverNow()), 250)
    return () => clearInterval(timer)
  }, [])
  return now
}
