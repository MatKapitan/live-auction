import { vi } from 'vitest'
import type { LiveEvent } from '../api/types'

type Subscription = { socket: FakeSocket; id: string; destination: string; confirm: () => void }

/** Plays the server behind /ws. It speaks just enough STOMP for our page. */
export class FakeLive {
  readonly addresses: string[] = []
  subscriptions: Subscription[] = []
  /** While false, nobody can connect. */
  reachable = true
  /** While true, subscriptions are not confirmed until confirmAll(). */
  holdReceipts = false
  private sockets: FakeSocket[] = []

  constructor() {
    const connect = (socket: FakeSocket) => this.connect(socket)
    vi.stubGlobal(
      'WebSocket',
      class extends FakeSocket {
        constructor(address: string) {
          super(address)
          connect(this)
        }
      },
    )
  }

  /** Sends an event to everybody who watches its auction. */
  push(event: LiveEvent) {
    for (const { socket, id, destination } of this.subscriptions) {
      if (destination !== `/topic/auctions/${event.auctionId}`) continue
      socket.receive('MESSAGE', { subscription: id, 'message-id': event.eventId, destination }, JSON.stringify(event))
    }
  }

  confirmAll() {
    this.holdReceipts = false
    this.subscriptions.forEach((subscription) => subscription.confirm())
  }

  /** The connection breaks, and nobody can connect again until "reachable" is true. */
  breakDown() {
    this.reachable = false
    this.sockets.forEach((socket) => socket.close())
  }

  private connect(socket: FakeSocket) {
    this.addresses.push(socket.address)
    this.sockets.push(socket)
    socket.onSend = (command, headers) => {
      if (command === 'CONNECT') socket.receive('CONNECTED', { version: '1.2', 'heart-beat': '0,0' })
      if (command === 'DISCONNECT') socket.receive('RECEIPT', { 'receipt-id': headers.receipt })
      if (command === 'SUBSCRIBE') {
        const confirm = () => socket.receive('RECEIPT', { 'receipt-id': headers.receipt })
        this.subscriptions.push({ socket, id: headers.id, destination: headers.destination, confirm })
        if (!this.holdReceipts) confirm()
      }
    }
    socket.onEnd = () => {
      this.sockets = this.sockets.filter((other) => other !== socket)
      this.subscriptions = this.subscriptions.filter((subscription) => subscription.socket !== socket)
    }
    setTimeout(() => (this.reachable ? socket.open() : socket.close()))
  }
}

class FakeSocket {
  static readonly OPEN = 1
  readyState = 0
  onopen?: () => void
  onmessage?: (message: { data: string }) => void
  onclose?: (event: { code: number; reason: string; wasClean: boolean }) => void
  onSend?: (command: string, headers: Record<string, string>) => void
  onEnd?: () => void
  readonly address: string

  constructor(address: string) {
    this.address = address
  }

  open() {
    if (this.readyState !== 0) return
    this.readyState = 1
    this.onopen?.()
  }

  send(data: string) {
    const [command, ...lines] = data.split('\n\n')[0].split('\n')
    this.onSend?.(command, Object.fromEntries(lines.map((line) => line.split(/:(.*)/).slice(0, 2))))
  }

  receive(command: string, headers: Record<string, string>, body = '') {
    const lines = Object.entries(headers).map(([name, value]) => `${name}:${value}`)
    // Never at once: on a real network, an answer cannot arrive while the browser is still sending.
    queueMicrotask(() => this.onmessage?.({ data: `${[command, ...lines].join('\n')}\n\n${body}\0` }))
  }

  close() {
    if (this.readyState === 3) return
    this.readyState = 3
    this.onEnd?.()
    this.onclose?.({ code: 1006, reason: '', wasClean: false })
  }
}
