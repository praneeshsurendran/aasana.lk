import { useCallback, useEffect, useRef, useState } from 'react'
import { ArrowLeft, ArrowRight, LockKeyhole } from 'lucide-react'
import { Link, useNavigate, useParams } from 'react-router'
import { useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { Button, buttonClass } from '../../components/atoms/Button'
import { StatusPill } from '../../components/atoms/StatusPill'
import { HoldCountdownTimer } from '../../components/molecules/HoldCountdownTimer'
import { BookingTimeline } from '../../components/organisms/BookingTimeline'
import { useBookingPolling, useCheckout } from '../../queries/useBookingQueries'
import { useEvent } from '../../queries/useEventQueries'
import { useSeatSelectionStore } from '../../store/useSeatSelectionStore'
import { money } from '../../utils/formatters'
import { seatApi } from '../../api/seat.api'
import { queryKeys } from '../../queries/queryKeys'
import { ApiError } from '../../types/problemDetail.types'

export default function CheckoutPage() {
  const { id = '', bookingId = '' } = useParams()
  const assign = useNavigate()
  const client = useQueryClient()
  const event = useEvent(id)
  const draft = useSeatSelectionStore()
  const checkout = useCheckout()
  const [holdIssue, setHoldIssue] = useState('')
  const sending = useRef(false)
  const [cancelling, setCancelling] = useState(false)
  const booking = useBookingPolling(bookingId)
  const status = booking.data?.status
  const active = draft.eventId === id && draft.holds.length > 0
  const expiry = active ? draft.holds.map(hold => hold.expiresAt).sort()[0] : undefined
  const discard = useCallback((message: string) => {
    useSeatSelectionStore.getState().reset(id)
    setHoldIssue(message)
    void client.invalidateQueries({ queryKey: queryKeys.seats(id) })
  }, [id, client])
  const expire = useCallback(() => {
    if (!sending.current) discard('Your seat hold expired. Select your seats again.')
  }, [discard])
  useEffect(() => {
    if (!status || status === 'PENDING') return
    void client.invalidateQueries({ queryKey: queryKeys.seats(id) })
    void client.invalidateQueries({ queryKey: queryKeys.myBookings })
    if (status === 'CONFIRMED') void client.invalidateQueries({ queryKey: queryKeys.tickets })
  }, [client, status, id])

  async function place() {
    if (sending.current || holdIssue || !expiry) return
    if (expiry && Date.parse(expiry) <= Date.now()) { expire(); return }
    sending.current = true
    try {
      const holds = draft.holds.map(({ seatId, holdId }) => ({ seatId, holdId }))
      const placed = await checkout.mutateAsync({
        input: { eventId: id, seatIds: holds.map(hold => hold.seatId), holds },
        idempotencyKey: draft.getKey(),
      })
      if (useSeatSelectionStore.getState().holds === draft.holds) draft.reset(id)
      assign(`/events/${id}/checkout/${placed.id}`, { replace: true })
    } catch (error) {
      if (error instanceof ApiError && error.status === 409) {
        discard('Your held seats could not be confirmed. Select your seats again.')
      } else if (Date.parse(expiry) <= Date.now()) {
        discard('Your seat hold expired. Check My Tickets before starting a new booking.')
      } else {
        toast.error(error instanceof Error ? error.message : 'Could not submit booking.')
      }
    } finally { sending.current = false }
  }
  async function cancel() {
    if (sending.current) return
    sending.current = true
    setCancelling(true)
    try {
      await Promise.allSettled(draft.holds.map(hold => seatApi.release(hold)))
      draft.reset(id)
      void client.invalidateQueries({ queryKey: queryKeys.seats(id) })
      assign(`/events/${id}/seats`)
    } finally {
      sending.current = false
      setCancelling(false)
    }
  }
  const rows = booking.data?.seats.map(seat => ({ id: seat.seatId, label: seat.seatLabel, price: seat.unitPrice }))
    ?? (active ? draft.holds.map(hold => ({ id: hold.seatId, label: hold.seatLabel, price: hold.unitPrice })) : [])
  const total = booking.data?.totalAmount ?? rows.reduce((sum, row) => sum + row.price, 0)
  return <div className="site-container page-section">
    {!bookingId && <Link className="back-link" to={`/events/${id}/seats`} onClick={event => { event.preventDefault(); void cancel() }}><ArrowLeft size={16} /> Change seats</Link>}
    <div className="page-heading"><h1>{bookingId ? 'Booking status' : 'Review your booking'}</h1><p>{event.data?.title}</p></div>
    <div className="seat-layout">
      <article className="panel checkout-panel">
        {status && <><StatusPill status={status} /><BookingTimeline status={status} /></>}
        {bookingId && !status && <p role="status">Loading booking status…</p>}
        {booking.error && <div className="error-box" role="alert">{booking.error.message} <Button onClick={() => void booking.refetch()}>Refresh</Button></div>}
        {status === 'FAILED' && <p role="alert">Your booking did not complete. Choose your seats again to start a new booking.</p>}
        {expiry && !bookingId && <HoldCountdownTimer expiresAt={expiry} onExpire={expire} />}
        {holdIssue && <div className="error-box" role="alert">{holdIssue}</div>}
        {!!rows.length && <ul className="checkout-seats">{rows.map(row => <li key={row.id}><span>{row.label}</span><strong>{money(row.price)}</strong></li>)}</ul>}
        {!rows.length && !bookingId && <p>Choose seats before checking out.</p>}
      </article>
      <aside className="panel seat-summary">
        <h2><LockKeyhole size={20} /> Order summary</h2>
        <div className="price-total"><span>Total</span><strong>{money(total)}</strong></div>
        {status === 'CONFIRMED' ? <Link className={buttonClass()} to="/my-tickets">View My Tickets <ArrowRight size={17} /></Link>
          : holdIssue || status === 'FAILED' || (!bookingId && !rows.length) ? <Link className={buttonClass()} to={`/events/${id}/seats`}>Choose seats</Link>
          : !bookingId ? <Button className="w-full" disabled={checkout.isPending || cancelling || !expiry} onClick={() => void place()}>
            {checkout.isPending ? 'Submitting…' : checkout.isError ? 'Retry booking' : 'Confirm booking'} <ArrowRight size={17} />
          </Button> : null}
      </aside>
    </div>
  </div>
}
