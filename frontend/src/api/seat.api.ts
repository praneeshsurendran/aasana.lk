import { api } from './client'
import type { Hold, HoldInput, Seat, SeatInput } from '../types/seat.types'

export const seatApi = {
  list: async (eventId: string, signal?: AbortSignal) =>
    (await api.get<Seat[]>(`/api/events/${eventId}/seats`, { signal, skipSession: true })).data,
  hold: async (input: HoldInput) =>
    (await api.post<Hold>('/api/seats/hold', input)).data,
  release: async (input: HoldInput) => {
    await api.post('/api/seats/release', input)
  },
  initialize: async (id: string, seats: SeatInput[]) =>
    (await api.post<{ eventId: string; addedSeats: number }>(`/api/events/${id}/seats/initialize`, { seats })).data,
}
