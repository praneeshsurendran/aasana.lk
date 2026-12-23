import type { HoldInput } from './seat.types'

export type CheckoutHold = Pick<HoldInput, 'seatId' | 'holdId'>
export interface BookingInput { eventId: string; seatIds: string[]; holds?: CheckoutHold[] }
export interface Booking {
  id: string; attendeeId: string; eventId: string; status: 'PENDING' | 'CONFIRMED' | 'FAILED'
  totalAmount: number; createdAt: string; failureCode: string | null
  seats: { seatId: string; seatLabel: string; unitPrice: number }[]
}
