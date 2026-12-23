import { ArrowUpRight, CalendarDays, MapPin } from 'lucide-react'
import { Link } from 'react-router'
import { eventMedia } from '../../utils/eventMedia'
import type { EventDetails } from '../../types/event.types'
import { dateBadge, eventDate, eventTime, fromPrice } from '../../utils/formatters'
import { buttonClass } from '../atoms/Button'
import { PriceTag } from '../molecules/PriceTag'

export function EventCard({ event }: { event: EventDetails }) {
  const media = eventMedia(event)
  const date = dateBadge(event.eventDate)
  const href = `/events/${event.id}`
  return <article className="event-card">
    <Link to={href} className="poster" aria-label={event.title}>
      <img src={media.image} loading="lazy" alt="" width={885} height={444} />
      <span className="date-badge"><strong>{date.day}</strong><small>{date.month}</small></span>
    </Link>
    <div className="event-card-body">
      {media.category !== 'All Events' && <span className="event-category">{media.category}</span>}
      <h3><Link to={href}>{event.title}</Link></h3>
      <p><CalendarDays size={14} />{eventDate(event.eventDate)} · {eventTime(event.eventDate)}</p>
      <p><MapPin size={14} />{event.venue.name}</p>
      <div className="event-card-footer">
        <PriceTag price={fromPrice(event)} from />
        <Link className={`${buttonClass()} card-cta`} to={href} aria-label={`Buy tickets for ${event.title}`}>Buy Tickets <ArrowUpRight size={14} /></Link>
      </div>
    </div>
  </article>
}
