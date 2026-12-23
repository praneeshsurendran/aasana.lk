import { useState, type FormEvent } from 'react'
import { ChartNoAxesCombined, Plus } from 'lucide-react'
import { Link } from 'react-router'
import { toast } from 'sonner'
import { useOrganizerEvents } from '../../queries/useEventQueries'
import { useInitializeSeats, useSeats } from '../../queries/useSeatQueries'
import { Button, buttonClass } from '../../components/atoms/Button'
import { Input } from '../../components/atoms/Input'
import { StatusPill } from '../../components/atoms/StatusPill'
import { Spinner } from '../../components/atoms/Spinner'
import { FormField } from '../../components/molecules/FormField'
import { Modal } from '../../components/molecules/Modal'
import { DataTable, Pagination } from '../../components/organisms/DataTable'
import { eventDate, money } from '../../utils/formatters'
import type { EventDetails } from '../../types/event.types'
import { EventFormModal } from './EventFormModal'

function SeatSetup({ event, close }: { event: EventDetails; close: () => void }) {
  const initialize = useInitializeSeats(event.id)
  const seats = useSeats(event.id)
  const [error, setError] = useState('')
  function submit(formEvent: FormEvent<HTMLFormElement>) {
    formEvent.preventDefault()
    const form = new FormData(formEvent.currentTarget)
    const tier = event.ticketTiers.find(tier => tier.sectionCode === form.get('section'))
    const label = String(form.get('row')).trim().toUpperCase()
    const count = Number(form.get('count'))
    if (!tier || !label || !Number.isInteger(count) || count < 1 || count > 200) { setError('Choose a tier, enter a row label and enter 1–200 seats.'); return }
    const inputs = Array.from({ length: count }, (_, index) => ({
      sectionCode: tier.sectionCode, rowLabel: label, seatNumber: index + 1, price: tier.price,
    }))
    initialize.mutate(inputs, { onSuccess: result => toast.success(`Added ${result.addedSeats} seats.`), onError: error => setError(error.message) })
  }
  return <Modal title={`Seating · ${event.title}`} onClose={close}>
    <div className="stats-row">
      <div><small>Seats configured</small><strong>{seats.data?.length ?? '—'}</strong></div>
      <div><small>Booked seats</small><strong>{seats.data?.filter(seat => seat.status === 'BOOKED').length ?? '—'}</strong></div>
    </div>
    {event.ticketTiers.length ? <form className="form-stack" onSubmit={submit}>
      <FormField label="Section / tier"><select className="field-input" name="section">
        {event.ticketTiers.map(tier => <option key={tier.id} value={tier.sectionCode}>{tier.name} · {money(tier.price)}</option>)}
      </select></FormField>
      <div className="form-columns">
        <FormField label="Row label"><Input name="row" placeholder="A" maxLength={40} required /></FormField>
        <FormField label="Number of seats"><Input type="number" name="count" min="1" max="200" required /></FormField>
      </div>
      {error && <p className="error-box" role="alert">{error}</p>}
      <Button type="submit" disabled={initialize.isPending}>Add seats</Button>
    </form> : <p>Add ticket tiers before laying out seats.</p>}
  </Modal>
}
export default function OrganizerDashboardPage() {
  const [page, setPage] = useState(0)
  const events = useOrganizerEvents({ page, size: 20 })
  const [editing, setEditing] = useState<EventDetails | 'new' | null>(null)
  const [seating, setSeating] = useState<EventDetails | null>(null)
  const ownEvents = events.data?.content ?? []
  return <>
    <div className="page-heading split-heading"><div><h1>Manage events</h1><p>Publish events, configure seating and track sales by event.</p></div>
      <Button onClick={() => setEditing('new')}><Plus size={17} /> Create event</Button></div>
    {events.isPending ? <Spinner /> : events.isError ? <p className="error-box" role="alert">{events.error.message}</p>
      : <DataTable rows={ownEvents} empty="You have no events yet." columns={[
        { label: 'Event', cell: event => <strong>{event.title}</strong> },
        { label: 'Venue', cell: event => event.venue.name },
        { label: 'Date', cell: event => eventDate(event.eventDate) },
        { label: 'Status', cell: event => <StatusPill status={event.status} /> },
        { label: 'Actions', cell: event => <div className="inline-actions"><Button variant="outline" onClick={() => setEditing(event)}>Edit</Button>
          <Button variant="outline" onClick={() => setSeating(event)}>Seating</Button>
          <Link className={buttonClass('secondary')} aria-label={`Sales for ${event.title}`} to={`/organizer/events/${event.id}/sales`}><ChartNoAxesCombined size={16} /> Sales</Link></div> },
      ]} />}
    <Pagination result={events.data} busy={events.isPlaceholderData} onChange={setPage} label="Organizer event pages" />
    {editing && <EventFormModal event={editing === 'new' ? undefined : editing} onClose={() => setEditing(null)} />}
    {seating && <SeatSetup event={seating} close={() => setSeating(null)} />}
  </>
}
