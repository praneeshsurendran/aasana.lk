import { api } from './client'
import type { EventSales } from '../types/sales.types'
import type { Booking, BookingInput } from '../types/booking.types'

export const bookingApi = {
  sales: async (eventId: string, days: number, signal?: AbortSignal) =>
    (await api.get<EventSales>(`/api/bookings/events/${eventId}/sales`, { params: { days }, signal })).data,
  checkout: async (input: BookingInput, key: string) =>
    (await api.post<Booking>('/api/bookings', input, { idempotencyKey: key })).data,
  get: async (id: string, signal?: AbortSignal) =>
    (await api.get<Booking>(`/api/bookings/${id}`, { signal })).data,
}
