import { useEffect, useState } from 'react'
import { Ticket as TicketIcon } from 'lucide-react'
import { useTicketQr } from '../../queries/useTicketAuditQueries'
import { useEvent } from '../../queries/useEventQueries'
import type { Ticket } from '../../types/ticketAudit.types'
import { StatusPill } from '../atoms/StatusPill'
import { Spinner } from '../atoms/Spinner'

export function QrTicketCard({ ticket }: { ticket: Ticket }) {
  const qr = useTicketQr(ticket.id)
  const event = useEvent(ticket.eventId)
  const [image, setImage] = useState('')
  useEffect(() => {
    if (!qr.data) return
    const url = URL.createObjectURL(qr.data)
    setImage(url)
    return () => URL.revokeObjectURL(url)
  }, [qr.data])

  return <article className="panel qr-card">
    <header><TicketIcon size={19} /><StatusPill status={ticket.status} /></header>
    <h2>{event.data?.title || 'Event ticket'}</h2><p>{ticket.seatLabel} · {event.data?.venue.name ?? 'Assigned seating'}</p>
    {qr.isError ? <div className="error-box" role="alert">{qr.error.message}</div>
      : image ? <img src={image} alt="Ticket QR code" width={160} height={160} /> : <Spinner label="Loading ticket QR" />}
    <code>{ticket.ticketCode}</code>
    {image && <a href={image} download={`ticket-${ticket.id}.png`} className="text-link">Download QR</a>}
  </article>
}
