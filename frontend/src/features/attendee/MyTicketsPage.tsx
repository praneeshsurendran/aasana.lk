import { useState } from 'react'
import { Link } from 'react-router'
import { useTickets } from '../../queries/useTicketAuditQueries'
import { QrTicketCard } from '../../components/molecules/QrTicketCard'
import { Pagination } from '../../components/organisms/DataTable'
import { Spinner } from '../../components/atoms/Spinner'
import { Button, buttonClass } from '../../components/atoms/Button'

export default function MyTicketsPage() {
  const [page, setPage] = useState(0)
  const tickets = useTickets(page)
  return <div className="site-container page-section"><div className="page-heading"><h1>My tickets</h1><p>Present your QR code at the venue entrance.</p></div>
    <div className="inline-actions">
      <Button variant="outline" onClick={() => void tickets.refetch()} disabled={tickets.isFetching}>Refresh tickets</Button>
      <Link className={buttonClass('outline')} to="/my-bookings">My bookings</Link>
    </div>
    {tickets.isPending ? <Spinner label="Loading tickets" /> : tickets.isError ? <p className="error-box" role="alert">{tickets.error.message}</p>
      : tickets.data.content.length ? <div className="ticket-grid">{tickets.data.content.map(ticket => <QrTicketCard key={ticket.id} ticket={ticket} />)}</div>
        : <div className="panel empty-state"><p>{tickets.data.totalElements ? "No tickets on this page." : "You have no tickets yet. Tickets appear here after your booking is processed."}</p><Link className={buttonClass()} to="/#events">Find events</Link></div>}
    <Pagination result={tickets.data} busy={tickets.isPlaceholderData} onChange={setPage} label="Ticket pages" />
  </div>
}
