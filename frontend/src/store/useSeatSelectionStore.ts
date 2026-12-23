import { create } from 'zustand'
import type { Hold, Seat } from '../types/seat.types'
import { maxSeats } from '../utils/constants'
import { checkoutKey } from '../utils/idempotency'

interface Selection {
  eventId: string | null
  selectedSeats: Seat[]
  holds: Hold[]
  attempt?: { signature: string; key: string }
  toggle: (seat: Seat) => void
  remove: (id: string) => void
  setHolds: (holds: Hold[]) => void
  getKey: () => string
  reset: (eventId?: string) => void
}

export const useSeatSelectionStore = create<Selection>((set, get) => ({
  eventId: null,
  selectedSeats: [],
  holds: [],
  toggle: seat => set(state => {
    if (state.holds.length) return state
    const current = state.eventId === seat.eventId ? state.selectedSeats : []
    const exists = current.some(item => item.id === seat.id)
    if (!exists && (seat.status !== 'AVAILABLE' || current.length >= maxSeats)) return state
    const selectedSeats = exists ? current.filter(item => item.id !== seat.id) : [...current, seat]
    return { eventId: seat.eventId, selectedSeats, attempt: undefined }
  }),
  remove: id => set(state => ({ selectedSeats: state.selectedSeats.filter(seat => seat.id !== id), attempt: undefined })),
  setHolds: holds => set({ holds }),
  getKey: () => {
    const { eventId, selectedSeats, attempt } = get()
    if (!eventId || !selectedSeats.length) throw new Error('Select at least one seat.')
    const next = checkoutKey(eventId, selectedSeats.map(seat => seat.id), attempt)
    set({ attempt: next })
    return next.key
  },
  reset: eventId => set({ eventId: eventId ?? null, selectedSeats: [], holds: [], attempt: undefined }),
}))
