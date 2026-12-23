import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { eventApi } from '../api/event.api'
import type { EventFilters, EventInput, PageFilters } from '../types/event.types'
import { queryKeys as key } from './queryKeys'

export const useOrganizerEvents = (filters: EventFilters) => useQuery({
  queryKey: key.organizerEvents(filters), queryFn: ({ signal }) => eventApi.mine(filters, signal), staleTime: 120_000, placeholderData: keepPreviousData,
})
export const marketplacePageSize = 24
export const useMarketplace = (filters: EventFilters) => useQuery({
  queryKey: key.marketplace(filters),
  queryFn: ({ signal }) => eventApi.list(filters, signal),
  staleTime: 120_000,
})
export const useEvent = (id: string) => useQuery({
  queryKey: key.event(id), queryFn: ({ signal }) => eventApi.get(id, signal), enabled: Boolean(id), staleTime: 120_000,
})
export const useVenues = (filters: PageFilters) => useQuery({
  queryKey: key.venues(filters),
  queryFn: ({ signal }) => eventApi.venues(filters, signal),
})
export function useSaveEvent() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({ input, id }: { input: EventInput; id?: string }) => eventApi.save(input, id),
    onSuccess: () => client.invalidateQueries({ queryKey: key.events }),
  })
}
