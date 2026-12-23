import { useMemo } from 'react'
import type { Seat } from '../../types/seat.types'
import { SeatNode } from '../atoms/SeatNode'
import { money } from '../../utils/formatters'

export function InteractiveSeatMap({ seats, selected, locked, onSelect, sectionNames }: {
  seats: Seat[]; selected: readonly Seat[]; locked: boolean; onSelect: (seat: Seat) => void; sectionNames?: Record<string, string>
}) {
  const sections = useMemo(() => {
    const groups = new Map<string, Map<string, Seat[]>>()
    for (const seat of seats) {
      const rows = groups.get(seat.sectionCode) ?? new Map<string, Seat[]>()
      const row = rows.get(seat.rowLabel) ?? []
      row.push(seat)
      rows.set(seat.rowLabel, row)
      groups.set(seat.sectionCode, rows)
    }
    return Array.from(groups, ([section, rows]) => ({
      section,
      price: Math.min(...Array.from(rows.values()).flat().map(seat => seat.price)),
      rows: Array.from(rows, ([label, seats]) => [label, [...seats].sort((a, b) => a.seatNumber - b.seatNumber)] as const)
        .sort(([left], [right]) => left.localeCompare(right, 'en', { numeric: true })),
    })).sort((left, right) => right.price - left.price)
  }, [seats])
  const selectedIds = new Set(selected.map(seat => seat.id))
  return <div className="seat-map panel">
    <div className="seat-legend" aria-label="Seat legend">
      {Object.entries({ available: 'Available', selected: 'Selected', held: 'Held', booked: 'Booked' }).map(([status, label]) =>
        <span key={status}><i className={`seat-node--${status}`} />{label}</span>)}
    </div>
    {sections.length ? <>
      <div className="stage">Stage</div>
      {sections.map(({ section, price, rows }) => <section className="seat-section" key={section}>
        <h2>{sectionNames?.[section] ?? section} <small>{money(price)}</small></h2>
        <div className="seat-scroll"><div className="seat-rows">
          {rows.map(([label, row]) => <div className="seat-row" key={label}>
            <strong aria-label={`Row ${label}`}>{label}</strong>
            {row.map(seat => <SeatNode key={seat.id} seat={seat} selected={selectedIds.has(seat.id)} locked={locked} onSelect={onSelect} />)}
          </div>)}
        </div></div>
      </section>)}
    </> : <p className="empty-state">Seating has yet to open for this event.</p>}
  </div>
}
