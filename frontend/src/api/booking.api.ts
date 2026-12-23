import { api } from './client'
import type { Page } from '../types/event.types'
import type { EventSales } from '../types/sales.types'
import type { Booking, BookingInput } from '../types/booking.types'

export const bookingApi = {
  mine: async (page: number, signal?: AbortSignal) =>
    (await api.get<Page<Booking>>('/api/bookings/me', { params: { page, size: 20 }, signal })).data,
  sales: async (eventId: string, days: number, signal?: AbortSignal) =>
    (await api.get<EventSales>(`/api/bookings/events/${eventId}/sales`, { params: { days }, signal })).data,
  checkout: async (input: BookingInput, key: string) =>
    (await api.post<Booking>('/api/bookings', input, { idempotencyKey: key })).data,
  get: async (id: string, signal?: AbortSignal) =>
    (await api.get<Booking>(`/api/bookings/${id}`, { signal })).data,
}
