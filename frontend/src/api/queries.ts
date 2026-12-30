import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef } from 'react'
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

/**
 * Loads the history again whenever the version of the auction changes. So it always contains the bid that
 * made the shown price, also the last one before the auction closed.
 */
export function useBidHistory(auctionId: number, auctionVersion: number) {
  const history = useInfiniteQuery({
    queryKey: ['auction', auctionId, 'bids'],
    queryFn: ({ pageParam }) =>
      getJson<History>(`/api/auctions/${auctionId}/bids?size=10${pageParam ? `&before=${pageParam}` : ''}`),
    initialPageParam: null as number | null,
    getNextPageParam: (page) => page.nextBefore,
    refetchInterval: (query) => (query.state.status === 'error' ? REFRESH_MS : false),
  })

  const { refetch } = history
  const loadedVersion = useRef(auctionVersion)
  useEffect(() => {
    if (loadedVersion.current === auctionVersion) return
    loadedVersion.current = auctionVersion
    void refetch()
  }, [auctionVersion, refetch])

  return history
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
