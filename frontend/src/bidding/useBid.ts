import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useRef } from 'react'
import { isWorthRetrying } from '../api/queryClient'
import { attemptFor, type BidAttempt } from './bidAttempt'
import { placeBid } from './placeBid'

/** Sends a bid. If no clear answer comes back, it repeats the same bid with the same id. */
export function useBid(auctionId: number) {
  const client = useQueryClient()
  const unanswered = useRef<BidAttempt | null>(null)

  return useMutation({
    mutationFn: (amountCents: number) => {
      unanswered.current = attemptFor(unanswered.current, amountCents)
      return placeBid(auctionId, unanswered.current)
    },
    retry: (failures, error) => failures < 2 && isWorthRetrying(error),
    onSuccess: () => {
      unanswered.current = null
    },
    onError: (error) => {
      if (!isWorthRetrying(error)) unanswered.current = null
    },
    onSettled: () => client.invalidateQueries({ queryKey: ['auction', auctionId] }),
  })
}
