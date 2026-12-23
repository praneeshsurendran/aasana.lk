export type SeatStatus = 'AVAILABLE' | 'HELD' | 'BOOKED'
export interface Seat {
  id: string; eventId: string; sectionCode: string; rowLabel: string; seatNumber: number
  price: number; status: SeatStatus
}
export type SeatInput = Omit<Seat, 'id' | 'eventId' | 'status'>
export interface HoldInput { eventId: string; seatId: string; holdId: string }
export interface Hold extends HoldInput {
  seatLabel: string; unitPrice: number; expiresAt: string; status: 'ACTIVE' | 'CONFIRMED' | 'RELEASED' | 'EXPIRED'
}
