import { useState } from 'react'
import { Link } from 'react-router'
import { buttonClass } from '../../components/atoms/Button'
import { Spinner } from '../../components/atoms/Spinner'
import { StatusPill } from '../../components/atoms/StatusPill'
import { DataTable, Pagination } from '../../components/organisms/DataTable'
import { useMyBookings } from '../../queries/useBookingQueries'
import { eventDate, eventTime, money } from '../../utils/formatters'

export default function MyBookingsPage() {
  const [page, setPage] = useState(0)
  const bookings = useMyBookings(page)

  return <div className="site-container page-section">
    <div className="page-heading split-heading">
      <h1>My bookings</h1>
      <Link className={buttonClass('outline')} to="/my-tickets">My tickets</Link>
    </div>
    {bookings.isPending ? <Spinner label="Loading bookings" />
      : bookings.isError ? <p className="error-box" role="alert">{bookings.error.message}</p>
      : <DataTable rows={bookings.data.content} empty={bookings.data.totalElements ? 'No bookings on this page.' : 'You have no bookings yet.'}
          columns={[
            { label: 'Booking', cell: booking => <code>{booking.id}</code> },
            { label: 'Date', cell: booking => `${eventDate(booking.createdAt)} · ${eventTime(booking.createdAt)}` },
            { label: 'Seats', cell: booking => booking.seats.length },
            { label: 'Total', cell: booking => money(booking.totalAmount) },
            { label: 'Status', cell: booking => <StatusPill status={booking.status} /> },
            { label: 'Details', cell: booking => <Link className="text-link"
              to={`/events/${booking.eventId}/checkout/${booking.id}`}>View booking</Link> },
          ]} />}
    <Pagination result={bookings.data} busy={bookings.isPlaceholderData} onChange={setPage} label="Booking pages" />
  </div>
}
