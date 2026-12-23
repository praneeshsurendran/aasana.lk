import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { eventApi } from '../api/event.api'
import type { EventFilters, EventInput } from '../types/event.types'
import { queryKeys as key } from './queryKeys'

export const useOrganizerEvents = (filters: EventFilters) => useQuery({
  queryKey: key.organizerEvents(filters), queryFn: ({ signal }) => eventApi.mine(filters, signal), staleTime: 120_000,
})
export const useMarketplace = () => useInfiniteQuery({
  queryKey: [...key.events, 'published-marketplace'],
  initialPageParam: 0,
  queryFn: ({ pageParam, signal }) => eventApi.list({ status: 'PUBLISHED', page: pageParam, size: 24 }, signal),
  getNextPageParam: (page) => page.page + 1 < page.totalPages ? page.page + 1 : undefined,
  staleTime: 120_000,
})
export const useEvent = (id: string) => useQuery({
  queryKey: key.event(id), queryFn: ({ signal }) => eventApi.get(id, signal), enabled: Boolean(id), staleTime: 120_000,
})
export const useVenues = () => useQuery({ queryKey: key.venues, queryFn: ({ signal }) => eventApi.venues(signal) })
export function useSaveEvent() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({ input, id }: { input: EventInput; id?: string }) => eventApi.save(input, id),
    onSuccess: () => client.invalidateQueries({ queryKey: key.events }),
  })
}
