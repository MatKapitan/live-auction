import { Client, ReconnectionTimeMode } from '@stomp/stompjs'
import type { LiveEvent } from '../api/types'

type Listener = {
  /** From now on every event arrives. Load the auction again now, not earlier: a bid could slip in between. */
  onReady: () => void
  onEvent: (event: LiveEvent) => void
  /** Called for every failed try. The next one follows by itself. */
  onLost: () => void
}

const RECEIPT = 'listening'

/** Listens to one auction until the returned function is called. It only listens: bids go over HTTP. */
export function openLiveChannel(auctionId: number, { onReady, onEvent, onLost }: Listener): () => void {
  const client = new Client({
    brokerURL: `${location.origin.replace(/^http/, 'ws')}/ws`,
    connectionTimeout: 5000,
    // 1, 2, 4, 8, 10, 10… seconds, so a server that just restarted is not flooded by everybody at once.
    reconnectDelay: 1000,
    reconnectTimeMode: ReconnectionTimeMode.EXPONENTIAL,
    maxReconnectDelay: 10_000,
    // The server sends a sign of life every 5 seconds. After two missing ones the connection is dead.
    // We send none: browsers slow down hidden tabs.
    heartbeatIncoming: 5000,
    heartbeatOutgoing: 0,
    discardWebsocketOnCommFailure: true, // do not wait for a goodbye from a dead connection
    onConnect: () => {
      client.watchForReceipt(RECEIPT, onReady)
      client.subscribe(`/topic/auctions/${auctionId}`, (message) => onEvent(JSON.parse(message.body) as LiveEvent), {
        receipt: RECEIPT,
      })
    },
    onWebSocketClose: onLost,
  })
  const disconnect = () => client.forceDisconnect()

  window.addEventListener('offline', disconnect)
  client.activate()
  return () => {
    window.removeEventListener('offline', disconnect)
    void client.deactivate()
  }
}
