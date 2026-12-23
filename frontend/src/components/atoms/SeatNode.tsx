import { memo } from 'react'
import type { Seat } from '../../types/seat.types'
import { money } from '../../utils/formatters'

export const SeatNode = memo(function SeatNode({ seat, selected, locked, onSelect }: {
  seat: Seat; selected: boolean; locked: boolean; onSelect: (seat: Seat) => void
}) {
  const status = selected ? 'selected' : seat.status.toLowerCase()
  const label = `Section ${seat.sectionCode} • Row ${seat.rowLabel} • Seat ${String(seat.seatNumber).padStart(2, '0')} • ${money(seat.price)}`
  return <button type="button" className={`seat-node seat-node--${status}`} title={label}
    aria-label={`${label} • ${status}`} aria-pressed={selected}
    disabled={locked || (!selected && seat.status !== 'AVAILABLE')} onClick={() => onSelect(seat)}>
    {seat.seatNumber}
  </button>
})
