import type { ReactNode } from 'react'
import { ChevronLeft, ChevronRight } from 'lucide-react'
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
export function Pagination({ page, total, onChange }: { page: number; total: number; onChange: (page: number) => void }) {
  return total > 1 ? <nav className="pagination" aria-label="Pagination">
    <Button variant="outline" disabled={page <= 0} onClick={() => onChange(page - 1)}><ChevronLeft size={16} /> Previous</Button>
    <span>Page {page + 1} of {total}</span>
    <Button variant="outline" disabled={page + 1 >= total} onClick={() => onChange(page + 1)}>Next <ChevronRight size={16} /></Button>
  </nav> : null
}
