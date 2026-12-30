import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { getJson } from '../api/client'
import type { Auction, History, LiveEvent } from '../api/types'
import { serverNow, syncServerClock } from '../lib/serverClock'
import { openLiveChannel } from './channel'
import { applyEvent, applyLoad, missesVersions, type Room, withOlderBids } from './room'

export type Connection = 'connecting' | 'live' | 'lost'

/** Without a live connection we ask for news, as often as a person can bear to wait. */
const ASK_MS = 1500
/** With a live connection we still look from time to time, in case something went wrong. */
const SAFETY_MS = 30_000

/** Everything about one auction, always up to date. */
export function useRoom(id: number) {
  const client = useQueryClient()
  const [connection, setConnection] = useState<Connection>('connecting')
  const [staleSince, setStaleSince] = useState(0)
  const arrived = useRef<LiveEvent[]>([])

  const query = useQuery({
    queryKey: ['auction', id],
    queryFn: async () => {
      const loaded = await loadRoom(id)
      return applyLoad(client.getQueryData<Room>(['auction', id]), loaded, arrived.current)
    },
    refetchInterval: ({ state }) => nextLoadIn(state.data?.auction, connection),
    gcTime: 0, // forget it when the person leaves: an old price is worse than a short "Loading…"
  })

  useEffect(() => {
    const queryKey = ['auction', id]
    let gapCheck: ReturnType<typeof setTimeout> | undefined
    let lost = false

    /** An answer that is already on its way may be too old, so it does not count. */
    async function loadAgain() {
      await client.cancelQueries({ queryKey })
      await client.invalidateQueries({ queryKey })
    }

    function eventIsMissing() {
      const room = client.getQueryData<Room>(queryKey)
      return room !== undefined && missesVersions(room.loadedVersion, arrived.current)
    }

    const close = openLiveChannel(id, {
      onReady() {
        if (lost) setStaleSince(Date.now())
        lost = false
        setConnection('live')
        void loadAgain()
      },
      onEvent(event) {
        arrived.current = [...arrived.current, event].slice(-100)
        client.setQueryData<Room>(queryKey, (room) => room && applyEvent(room, event))
        if (gapCheck === undefined && eventIsMissing()) {
          // Usually it is only late. A different wait for everybody, so not all viewers ask at the same moment.
          gapCheck = setTimeout(() => {
            gapCheck = undefined
            if (eventIsMissing()) void loadAgain()
          }, 1000 + Math.random() * 1000)
        }
      },
      onLost() {
        if (lost) return // only one more try that failed
        lost = true
        setConnection('lost')
        setStaleSince(Date.now())
        arrived.current = []
        void loadAgain()
      },
    })
    return () => {
      clearTimeout(gapCheck)
      close()
    }
  }, [client, id])

  const olderBids = useMutation({
    mutationFn: (before: number) => getJson<History>(historyPath(id, before)),
    onSuccess: (older) => client.setQueryData<Room>(['auction', id], (room) => room && withOlderBids(room, older)),
  })

  // After a break, nobody should bid on the old price. We need one fresh answer or event first.
  const offline = query.dataUpdatedAt < staleSince || (connection === 'lost' && query.isError)

  return { room: query.data, error: query.error, connection, offline, olderBids }
}

async function loadRoom(id: number): Promise<Room> {
  const [auction, history] = await Promise.all([
    getJson<Auction>(`/api/auctions/${id}`),
    getJson<History>(historyPath(id)),
  ])
  syncServerClock(auction.serverTime)
  return { auction, ...history, loadedVersion: auction.version }
}

function historyPath(id: number, before?: number): string {
  return `/api/auctions/${id}/bids?size=10${before === undefined ? '' : `&before=${before}`}`
}

/** The server opens and closes auctions within a second. No event tells us about the opening. */
function nextLoadIn(auction: Auction | undefined, connection: Connection): number | false {
  if (!auction || connection !== 'live') return auction?.status === 'CLOSED' ? false : ASK_MS
  if (auction.status === 'CLOSED') return false
  const nextChange = Date.parse(auction.status === 'SCHEDULED' ? auction.startsAt : auction.endsAt)
  return Math.min(Math.max(nextChange + 1000 - serverNow(), ASK_MS), SAFETY_MS)
}
