import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { syncServerClock } from '../lib/serverClock'
import { getJson, postForm, postJson } from './client'
import type { Auction, AuctionStatus, History, Me, MyBid, NewAuction } from './types'

/** How often open screens ask for news. Live events replace this in phase 5. */
const REFRESH_MS = 1500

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

export function useAuction(id: number) {
  return useQuery({
    queryKey: ['auction', id],
    queryFn: async () => {
      const auction = await getJson<Auction>(`/api/auctions/${id}`)
      syncServerClock(auction.serverTime)
      return auction
    },
    refetchInterval: (query) => (query.state.data?.status === 'CLOSED' ? false : REFRESH_MS),
  })
}

/** @param live false when the auction is closed and nothing can change any more */
export function useBidHistory(auctionId: number, live: boolean) {
  return useInfiniteQuery({
    queryKey: ['auction', auctionId, 'bids'],
    queryFn: ({ pageParam }) =>
      getJson<History>(`/api/auctions/${auctionId}/bids?size=10${pageParam ? `&before=${pageParam}` : ''}`),
    initialPageParam: null as number | null,
    getNextPageParam: (page) => page.nextBefore,
    refetchInterval: live ? REFRESH_MS : false,
  })
}

export function useMyBids(enabled: boolean) {
  return useQuery({
    queryKey: ['my-bids'],
    queryFn: () => getJson<MyBid[]>('/api/me/bids'),
    refetchInterval: REFRESH_MS,
    enabled,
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
