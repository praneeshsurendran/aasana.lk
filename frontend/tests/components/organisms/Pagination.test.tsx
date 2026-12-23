import { fireEvent, render, screen } from '@testing-library/react'
import { expect, it, vi } from 'vitest'
import { Pagination } from '../../../src/components/organisms/DataTable'

it('shows matching totals and moves between zero-based server pages', () => {
  const onChange = vi.fn()
  const data = { page: 1, size: 20, totalPages: 3, totalElements: 45, content: Array(20).fill(null) }
  render(<Pagination result={data} label="Event pages" onChange={onChange} />)

  expect(screen.getByRole('navigation', { name: 'Event pages' })).toBeTruthy()
  expect(screen.getByText('Page 2 of 3')).toBeTruthy()
  expect(screen.getByText('· 21–40 of 45')).toBeTruthy()
  fireEvent.click(screen.getByRole('button', { name: 'Previous' }))
  fireEvent.click(screen.getByRole('button', { name: 'Next' }))
  expect(onChange.mock.calls).toEqual([[0], [2]])
})

it('lets the user recover when the current page no longer exists', () => {
  const onChange = vi.fn()
  render(<Pagination result={{ page: 3, size: 20, totalPages: 1, totalElements: 5, content: [] }}
    label="Venue pages" onChange={onChange} />)

  expect((screen.getByRole('button', { name: 'Next' }) as HTMLButtonElement).disabled).toBe(true)
  fireEvent.click(screen.getByRole('button', { name: 'Back to results' }))
  expect(onChange).toHaveBeenCalledWith(0)
})
