import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { syncServerClock } from '../lib/serverClock'
import { getJson, postForm, postJson } from './client'
import type { Auction, AuctionStatus, Me, MyBid, NewAuction } from './types'

/** How often the lists ask for news. The auction room does not need to ask, see live/useRoom.ts. */
const REFRESH_MS = 3000

export function useAuctions(status: AuctionStatus) {
  return useQuery({
    queryKey: ['auctions', status],
    queryFn: async () => {
      const auctions = await getJson<Auction[]>(`/api/auctions?status=${status}`)
      if (auctions.length > 0) syncServerClock(auctions[0].serverTime)
      return auctions
    },
    refetchInterval: REFRESH_MS,
  })
}

export function useMyBids() {
  return useQuery({
    queryKey: ['my-bids'],
    queryFn: () => getJson<MyBid[]>('/api/me/bids'),
    refetchInterval: REFRESH_MS,
  })
}

export function useCreateAuction() {
  return useMutation({ mutationFn: (auction: NewAuction) => postJson<Auction>('/api/auctions', auction) })
}

/** The logged-in user, or null. This request also brings the CSRF token cookie. */
export function useMe() {
  return useQuery({
    queryKey: ['me'],
    queryFn: () => getJson<Me | null>('/api/auth/me'),
    staleTime: Infinity,
  })
}

async function login(credentials: { username: string; password: string }) {
  await postForm('/api/auth/login', credentials)
}

export function useLogin() {
  const client = useQueryClient()
  return useMutation({ mutationFn: login, onSuccess: () => client.invalidateQueries() })
}

/** Creates a throwaway user and logs in with it. There is only one kind of login to protect. */
export function useEnterAsDemoBidder() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async () => login(await postJson<{ username: string; password: string }>('/api/auth/demo')),
    onSuccess: () => client.invalidateQueries(),
  })
}

export function useLogout() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: () => postJson<null>('/api/auth/logout'),
    onSuccess: async () => {
      client.removeQueries({ queryKey: ['my-bids'] })
      await client.invalidateQueries()
    },
  })
}
