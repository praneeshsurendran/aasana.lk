import { Search, X } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { Button } from '../atoms/Button'

export function SearchBar({ query, onSearch }: { query: string; onSearch: (query: string) => void }) {
  const [value, setValue] = useState(query)
  function submit(event: FormEvent) { event.preventDefault(); onSearch(value.trim()) }
  return <form className="search-form" role="search" onSubmit={submit}>
    <label className="search-field"><Search size={21} /><input type="search" aria-label="Search events or venues"
      placeholder="Search events or venues" maxLength={200} value={value} onChange={event => setValue(event.target.value)} />
      {value && <button type="button" aria-label="Clear search" onClick={() => { setValue(''); onSearch('') }}><X size={17} /></button>}
    </label>
    <Button type="submit" variant="secondary">Search</Button>
  </form>
}
