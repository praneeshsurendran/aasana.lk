import { Check, Circle, LoaderCircle, X } from 'lucide-react'
import type { Booking } from '../../types/booking.types'

export function BookingTimeline({ status }: { status: Booking['status'] }) {
  const complete = status === 'CONFIRMED'
  const failed = status === 'FAILED'
  return <ol className="booking-timeline">
    <li><Check /> Request received</li>
    <li>{complete ? <Check /> : failed ? <X /> : <LoaderCircle className="animate-spin" />} {failed ? 'Seat confirmation failed' : 'Seat confirmation'}</li>
    <li>{complete ? <Check /> : <Circle />} Ticket issuance</li>
  </ol>
}
