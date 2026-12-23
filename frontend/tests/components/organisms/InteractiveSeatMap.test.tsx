import { fireEvent, render, screen } from '@testing-library/react'
import { expect, it, vi } from 'vitest'
import type { Seat } from '../../../src/types/seat.types'
import { InteractiveSeatMap } from '../../../src/components/organisms/InteractiveSeatMap'

it('lets an attendee select only available seats', () => {
  const seat: Seat = { id: 'a', eventId: 'event', sectionCode: 'VIP', rowLabel: 'A', seatNumber: 1, price: 12000, status: 'AVAILABLE' }
  const held: Seat = { ...seat, id: 'b', seatNumber: 2, status: 'HELD' }
  const booked: Seat = { ...seat, id: 'c', seatNumber: 3, status: 'BOOKED' }
  const select = vi.fn()
  const { rerender } = render(<InteractiveSeatMap seats={[seat, held, booked]} selected={[]} locked={false} onSelect={select} />)
  fireEvent.click(screen.getByRole('button', { name: /Seat 02/ }))
  fireEvent.click(screen.getByRole('button', { name: /Seat 03/ }))
  expect(select).not.toHaveBeenCalled()
  fireEvent.click(screen.getByRole('button', { name: /Seat 01/ }))
  expect(select).toHaveBeenCalledWith(seat)
  rerender(<InteractiveSeatMap seats={[seat, held, booked]} selected={[seat]} locked={false} onSelect={select} />)
  expect(screen.getByRole('button', { name: /Seat 01/ }).getAttribute('aria-pressed')).toBe('true')
})
