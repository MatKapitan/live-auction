import { MutationCache, QueryClient } from '@tanstack/react-query'
import { ApiError } from './client'

/** A 4xx answer is final. Everything else (5xx, no answer) may work the next time. */
export function isWorthRetrying(error: Error): boolean {
  return !(error instanceof ApiError) || error.status >= 500
}

export function createQueryClient({ retryDelay = 500 } = {}): QueryClient {
  const client: QueryClient = new QueryClient({
    defaultOptions: {
      queries: { retry: (failures, error) => failures < 2 && isWorthRetrying(error), retryDelay },
      // "always": fail at once while offline. The default would keep a bid and send it minutes later.
      mutations: { retry: false, retryDelay, networkMode: 'always' },
    },
    mutationCache: new MutationCache({
      onError: (error) => {
        // The login has ended, for example after a long break. Ask again who is logged in.
        if (error instanceof ApiError && error.status === 401) void client.invalidateQueries({ queryKey: ['me'] })
      },
    }),
  })
  return client
}
