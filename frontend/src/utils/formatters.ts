import type { EventDetails } from '../types/event.types'
import type { Seat } from '../types/seat.types'

const number = new Intl.NumberFormat('en-LK', { maximumFractionDigits: 2 })
export const money = (value: number) => `LKR ${number.format(value)}`
export const eventDate = (value: string) => new Intl.DateTimeFormat('en-LK', {
  weekday: 'short', day: 'numeric', month: 'short', timeZone: 'Asia/Colombo',
}).format(new Date(value))
export const eventTime = (value: string) => new Intl.DateTimeFormat('en-LK', {
  hour: 'numeric', minute: '2-digit', hour12: true, timeZone: 'Asia/Colombo',
}).format(new Date(value))
export const dateBadge = (value: string) => ({
  day: new Intl.DateTimeFormat('en', { day: '2-digit', timeZone: 'Asia/Colombo' }).format(new Date(value)),
  month: new Intl.DateTimeFormat('en', { month: 'short', timeZone: 'Asia/Colombo' }).format(new Date(value)),
})
export const fromPrice = (event: EventDetails) => event.ticketTiers.length ? Math.min(...event.ticketTiers.map(tier => tier.price)) : null
export const seatLabel = (seat: Seat) => `${seat.sectionCode} · ${seat.rowLabel}${String(seat.seatNumber).padStart(2, '0')}`
