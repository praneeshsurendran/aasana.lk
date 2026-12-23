import { useState } from 'react'
import { useVenues } from '../../queries/useEventQueries'
import type { Venue } from '../../types/event.types'
import { Input } from '../../components/atoms/Input'
import { Spinner } from '../../components/atoms/Spinner'
import { FormField } from '../../components/molecules/FormField'
import { Pagination } from '../../components/organisms/DataTable'

export function VenuePicker({ initial }: { initial?: Venue }) {
  const [search, setSearch] = useState('')
  const [page, setPage] = useState(0)
  const [selected, setSelected] = useState(initial)
  const venues = useVenues({ page, size: 20, search: search.trim() || undefined })
  const options = venues.data?.content ?? []
  const keepSelected = selected && !options.some(venue => venue.id === selected.id)

  return <div className="form-stack">
    <FormField label="Find a venue"><Input type="search" maxLength={200} placeholder="Name or city" value={search}
      onKeyDown={event => { if (event.key === 'Enter') event.preventDefault() }}
      onChange={event => { setSearch(event.target.value); setPage(0) }} /></FormField>
    <FormField label="Venue">
      <select className="field-input" name="venue" value={selected?.id ?? ''} required
        onChange={event => setSelected(options.find(venue => venue.id === event.target.value))}>
        <option value="" disabled>Select a venue</option>
        {keepSelected && <option value={selected.id}>{selected.name} · {selected.city}</option>}
        {options.map(venue => <option key={venue.id} value={venue.id}>{venue.name} · {venue.city}</option>)}
      </select>
    </FormField>
    {venues.isPending ? <Spinner label="Loading venues" /> : venues.isError
      ? <p className="error-box" role="alert">{venues.error.message}</p>
      : !options.length && <p>{search ? 'No venues match your search.' : 'No venues on this page.'}</p>}
    <Pagination result={venues.data} onChange={setPage} label="Venue pages" />
  </div>
}
