import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { bookingApi } from '../api/booking.api'
import type { BookingInput } from '../types/booking.types'
import { queryKeys as key } from './queryKeys'

export const useMyBookings = (page: number) => useQuery({
  queryKey: [...key.myBookings, page],
  queryFn: ({ signal }) => bookingApi.mine(page, signal),
  placeholderData: keepPreviousData,
})
export const useBookingPolling = (id: string) => useQuery({
  queryKey: key.booking(id), queryFn: ({ signal }) => bookingApi.get(id, signal), enabled: Boolean(id),
  refetchInterval: query => query.state.data?.status === 'PENDING' ? 2000 : false,
})
export const useEventSales = (eventId: string, days: number) => useQuery({
  queryKey: key.sales(eventId, days),
  queryFn: ({ signal }) => bookingApi.sales(eventId, days, signal),
  enabled: Boolean(eventId),
  refetchInterval: 60_000,
})
export function useCheckout() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({ input, idempotencyKey }: { input: BookingInput; idempotencyKey: string }) => bookingApi.checkout(input, idempotencyKey),
    onSuccess: booking => {
      client.setQueryData(key.booking(booking.id), booking)
      void client.invalidateQueries({ queryKey: key.seats(booking.eventId) })
      void client.invalidateQueries({ queryKey: key.tickets })
      void client.invalidateQueries({ queryKey: key.myBookings })
    },
  })
}
