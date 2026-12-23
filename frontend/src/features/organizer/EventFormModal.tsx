import { useState, type FormEvent } from 'react'
import { Button } from '../../components/atoms/Button'
import { Input } from '../../components/atoms/Input'
import { FormField } from '../../components/molecules/FormField'
import { Modal } from '../../components/molecules/Modal'
import { useSaveEvent, useVenues } from '../../queries/useEventQueries'
import type { EventDetails } from '../../types/event.types'
import { eventSchema } from '../../utils/validators'
import { TierPricingPanel, type EditableTier } from './TierPricingPanel'

const sriLankaDateTime = (iso: string) => new Date(Date.parse(iso) + 330 * 60_000).toISOString().slice(0, 16)

export function EventFormModal({ event, onClose }: { event?: EventDetails; onClose: () => void }) {
  const venues = useVenues()
  const save = useSaveEvent()
  const [tiers, setTiers] = useState<EditableTier[]>(() => (event?.ticketTiers ?? []).map(tier => ({ ...tier, rowId: tier.id })))
  const [error, setError] = useState('')
  function submit(formEvent: FormEvent<HTMLFormElement>) {
    formEvent.preventDefault()
    const form = new FormData(formEvent.currentTarget)
    const date = Date.parse(`${String(form.get('eventDate'))}:00+05:30`)
    const result = eventSchema.safeParse({
      title: form.get('title'), description: form.get('description'), venueId: form.get('venue'),
      status: form.get('status'), eventDate: Number.isFinite(date) ? new Date(date).toISOString() : '',
      ticketTiers: tiers,
    })
    if (!result.success) { setError(result.error.issues[0]?.message ?? 'Check the event details.'); return }
    setError('')
    save.mutate({ input: result.data, id: event?.id }, { onSuccess: onClose, onError: problem => setError(problem.message) })
  }

  return <Modal title={event ? 'Edit event' : 'Create event'} onClose={onClose}>
    <form className="form-stack" onSubmit={submit}>
      <FormField label="Event title"><Input name="title" defaultValue={event?.title} maxLength={200} required /></FormField>
      <FormField label="Description"><textarea className="field-input" name="description" maxLength={5000} defaultValue={event?.description ?? ''} rows={3} /></FormField>
      <FormField label="Venue"><select className="field-input" name="venue" defaultValue={event?.venue.id ?? ''} required>
        <option value="" disabled>Select a venue</option>{venues.data?.content.map(venue => <option key={venue.id} value={venue.id}>{venue.name} · {venue.city}</option>)}
      </select></FormField>
      <div className="form-columns">
        <FormField label="Date and time · Sri Lanka"><Input type="datetime-local" name="eventDate" defaultValue={event && sriLankaDateTime(event.eventDate)} required /></FormField>
        <FormField label="Status"><select className="field-input" name="status" defaultValue={event?.status ?? 'DRAFT'}>
          <option value="DRAFT">Draft</option><option value="PUBLISHED">Published</option><option value="CANCELLED">Cancelled</option>
        </select></FormField>
      </div>
      <TierPricingPanel tiers={tiers} onChange={setTiers} />
      {(error || venues.isError) && <p className="error-box" role="alert">{error || venues.error?.message}</p>}
      <Button type="submit" disabled={save.isPending || !venues.data?.content.length}>{save.isPending ? 'Saving…' : 'Save event'}</Button>
    </form>
  </Modal>
}
