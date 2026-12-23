import { ArrowLeft, ArrowUpRight, CalendarDays, MapPin } from 'lucide-react'
import { Link, useParams } from 'react-router'
import { Badge } from '../../components/atoms/Badge'
import { buttonClass } from '../../components/atoms/Button'
import { Spinner } from '../../components/atoms/Spinner'
import { PriceTag } from '../../components/molecules/PriceTag'
import { useEvent } from '../../queries/useEventQueries'
import { eventMedia } from '../../utils/eventMedia'
import { eventDate, eventTime, fromPrice } from '../../utils/formatters'

export default function EventDetailsPage() {
  const { id = '' } = useParams()
  const event = useEvent(id)
  if (event.isPending) return <Spinner label="Loading event" />
  if (event.isError) return <div className="site-container page-section" role="alert">{event.error.message}</div>
  const data = event.data
  const media = eventMedia(data)
  return <div className="site-container page-section">
    <Link to="/#events" className="back-link"><ArrowLeft size={16} /> All events</Link>
    <div className="details-grid">
      <img className="detail-image" src={media.hero} alt="" />
      <div className="detail-copy">
        <Badge tone="blue">{media.category === 'All Events' ? 'Live event' : media.category}</Badge><h1>{data.title}</h1>
        <div className="detail-meta"><p><CalendarDays size={18} /> {eventDate(data.eventDate)} · {eventTime(data.eventDate)}</p>
          <p><MapPin size={18} /> {data.venue.name}, {data.venue.city}</p></div>
        <p>{data.description}</p>
        <div className="detail-action"><PriceTag price={fromPrice(data)} from />
          {data.status === 'PUBLISHED' ? <Link to={`/events/${id}/seats`} className={buttonClass()}>Choose seats <ArrowUpRight size={18} /></Link>
            : <Badge>{data.status}</Badge>}
        </div>
      </div>
    </div>
    {!!data.ticketTiers.length && <section className="page-section"><h2>Ticket tiers</h2><div className="tier-list">
      {data.ticketTiers.map(tier => <div className="panel tier-item" key={tier.id}><strong>{tier.name}</strong><PriceTag price={tier.price} /></div>)}
    </div></section>}
  </div>
}
