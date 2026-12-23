import { useCallback, useEffect, useRef } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { ArrowLeft, ArrowRight, Armchair } from 'lucide-react'
import { toast } from 'sonner'
import { Button } from '../../components/atoms/Button'
import { Spinner } from '../../components/atoms/Spinner'
import { HoldCountdownTimer } from '../../components/molecules/HoldCountdownTimer'
import { useQueryClient } from '@tanstack/react-query'
import { queryKeys } from '../../queries/queryKeys'
import { InteractiveSeatMap } from '../../components/organisms/InteractiveSeatMap'
import { useEvent } from '../../queries/useEventQueries'
import { useHoldSeats, useSeats } from '../../queries/useSeatQueries'
import { useSeatSelectionStore } from '../../store/useSeatSelectionStore'
import { useAuthStore } from '../../store/useAuthStore'
import { seatApi } from '../../api/seat.api'
import { money, seatLabel } from '../../utils/formatters'
import type { Seat } from '../../types/seat.types'

export default function SeatSelectionPage() {
  const { id = '' } = useParams()
  const navigate = useNavigate()
  const client = useQueryClient()
  const event = useEvent(id)
  const seats = useSeats(id)
  const hold = useHoldSeats(id)
  const holding = useRef(false)
  const mounted = useRef(false)
  useEffect(() => {
    mounted.current = true
    return () => { mounted.current = false }
  }, [])
  const choice = useSeatSelectionStore()
  const user = useAuthStore(state => state.session?.user)
  useEffect(() => {
    const state = useSeatSelectionStore.getState()
    if (state.eventId === id) return
    if (state.holds.length) void Promise.allSettled(state.holds.map(item => seatApi.release(item)))
    state.reset(id)
  }, [id])
  const onSeat = useCallback((seat: Seat) => useSeatSelectionStore.getState().toggle(seat), [])
  const expiry = choice.holds.map(hold => hold.expiresAt).sort()[0]
  const expire = useCallback(() => {
    useSeatSelectionStore.getState().reset(id)
    void client.invalidateQueries({ queryKey: queryKeys.seats(id) })
    toast.error('Your seat hold expired. Choose seats again.')
  }, [id, client])
  async function proceed() {
    if (!user) { navigate('/login', { state: { returnTo: `/events/${id}/seats` } }); return }
    if (user.role !== 'ROLE_ATTENDEE') { toast.error('Sign in as an attendee to reserve seats.'); return }
    if (holding.current) return
    holding.current = true
    try {
      if (!choice.holds.length) {
        const result = await hold.mutateAsync(choice.selectedSeats.map(seat => seat.id))
        const current = useSeatSelectionStore.getState()
        if (!mounted.current || current.eventId !== id || current.selectedSeats !== choice.selectedSeats
          || useAuthStore.getState().session?.user.id !== user.id) {
          if (useAuthStore.getState().session?.user.id === user.id) {
            await Promise.allSettled(result.acquired.map(item => seatApi.release(item)))
            await client.invalidateQueries({ queryKey: queryKeys.seats(id) })
          }
          return
        }
        if (result.failedSeatIds.length) {
          result.failedSeatIds.forEach(choice.remove)
          toast.error('Some seats are no longer available. Please review your selection.')
          return
        }
        choice.setHolds(result.acquired)
      }
      navigate(`/events/${id}/checkout`)
    } finally { holding.current = false }
  }
  if (event.isPending || seats.isPending) return <Spinner label="Loading seating plan" />
  if (event.isError || seats.isError) return <div className="site-container page-section" role="alert">{event.error?.message ?? seats.error?.message}</div>
  const subtotal = choice.selectedSeats.reduce((sum, seat) => sum + seat.price, 0)
  return <div className="site-container page-section">
    <Link className="back-link" to={`/events/${id}`}><ArrowLeft size={16} /> {event.data.title}</Link>
    <div className="page-heading"><h1>Choose your seats</h1><p>{event.data.venue.name} · Select up to 10 seats</p></div>
    <div className="seat-layout">
      <InteractiveSeatMap seats={seats.data} selected={choice.selectedSeats} locked={hold.isPending || !!choice.holds.length} onSelect={onSeat}
        sectionNames={Object.fromEntries(event.data.ticketTiers.map(tier => [tier.sectionCode, tier.name]))} />
      <aside className="panel seat-summary"><h2><Armchair size={23} /> Your selection</h2>
        {expiry && <HoldCountdownTimer expiresAt={expiry} onExpire={expire} />}
        {choice.selectedSeats.length ? <ul>{choice.selectedSeats.map(seat => <li key={seat.id}><span>{seatLabel(seat)}</span><strong>{money(seat.price)}</strong></li>)}</ul>
          : <p>Select seats on the map to see them here.</p>}
        <div className="price-total"><span>Subtotal</span><strong>{money(subtotal)}</strong></div>
        <Button className="w-full" disabled={!choice.selectedSeats.length || hold.isPending}
          onClick={() => void proceed().catch(error => toast.error(error instanceof Error ? error.message : 'Unable to lock seats.'))}>
          {hold.isPending ? 'Locking seats…' : choice.holds.length ? 'Continue to Checkout' : 'Lock Seats & Checkout'} <ArrowRight size={17} />
        </Button>
      </aside>
    </div>
  </div>
}
