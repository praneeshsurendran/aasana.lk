import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { seatApi } from '../api/seat.api'
import { ApiError } from '../types/problemDetail.types'
import type { SeatInput } from '../types/seat.types'
import { queryKeys as key } from './queryKeys'

export const useSeats = (eventId: string) => useQuery({
  queryKey: key.seats(eventId), queryFn: ({ signal }) => seatApi.list(eventId, signal), enabled: Boolean(eventId),
})
export function useHoldSeats(eventId: string) {
  const client = useQueryClient()
  return useMutation({
    mutationFn: async (seatIds: string[]) => {
      const requests = seatIds.map(seatId => ({ seatId, eventId, holdId: crypto.randomUUID() }))
      const results = await Promise.allSettled(requests.map(input => seatApi.hold(input)))
      const acquired = results.flatMap(result => result.status === 'fulfilled' ? [result.value] : [])
      if (acquired.length === requests.length) return { acquired, failedSeatIds: [] }
      // An interrupted response can hide a successful hold. Release by the original IDs.
      await Promise.allSettled(requests.map(input => seatApi.release(input)))
      const failedSeatIds = requests.flatMap((request, index) => {
        const result = results[index]
        return result?.status === 'rejected' && result.reason instanceof ApiError
          && [404, 409].includes(result.reason.status) ? [request.seatId] : []
      })
      if (failedSeatIds.length !== requests.length - acquired.length) {
        throw new Error('Could not hold all selected seats. Try again.')
      }
      return { acquired: [], failedSeatIds }
    },
    onSettled: () => client.invalidateQueries({ queryKey: key.seats(eventId) }),
  })
}
export function useInitializeSeats(eventId: string) {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (seats: SeatInput[]) => seatApi.initialize(eventId, seats),
    onSuccess: () => client.invalidateQueries({ queryKey: key.seats(eventId) }),
  })
}
