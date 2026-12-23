import type { ReactNode } from 'react'
import { ChevronLeft, ChevronRight } from 'lucide-react'
import type { Page } from '../../types/event.types'
import { Button } from '../atoms/Button'

export interface Column<T> { label: string; cell: (row: T) => ReactNode }
export function DataTable<T extends { id: string }>({ rows, columns, empty = 'No records found.' }:
  { rows: readonly T[]; columns: Column<T>[]; empty?: string }) {
  return <div className="table-wrap panel"><table>
    <thead><tr>{columns.map(column => <th key={column.label} scope="col">{column.label}</th>)}</tr></thead>
    <tbody>{rows.length ? rows.map(row => <tr key={row.id}>{columns.map(column => <td key={column.label}>{column.cell(row)}</td>)}</tr>)
      : <tr><td colSpan={columns.length}>{empty}</td></tr>}</tbody>
  </table></div>
}
export function Pagination({ result, onChange, label, busy = false }: {
  result?: Page<unknown>; onChange: (page: number) => void; label: string; busy?: boolean
}) {
  if (!result) return null
  const { page, size, totalPages, totalElements, content } = result
  const outOfRange = page > 0 && page >= totalPages
  if (totalPages < 2 && !outOfRange) return null
  const first = page * size + 1
  const previous = outOfRange ? Math.max(0, totalPages - 1) : page - 1
  return <nav className="pagination" aria-label={label} aria-busy={busy}>
    <Button variant="outline" disabled={busy || page <= 0} onClick={() => onChange(previous)}>
      <ChevronLeft size={16} /> {outOfRange ? 'Back to results' : 'Previous'}
    </Button>
    <span aria-live="polite">{outOfRange ? 'This page is outside the current results.' :
      <><span>Page {page + 1} of {totalPages}</span>{content.length > 0 &&
        <small> · {first}–{first + content.length - 1} of {totalElements}</small>}</>}</span>
    <Button variant="outline" disabled={busy || page + 1 >= totalPages} onClick={() => onChange(page + 1)}>
      Next <ChevronRight size={16} />
    </Button>
  </nav>
}
