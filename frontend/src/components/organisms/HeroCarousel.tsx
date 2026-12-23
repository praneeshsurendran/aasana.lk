import { ArrowUpRight, CalendarDays, ChevronLeft, ChevronRight, MapPin, Zap } from 'lucide-react'
import { Link } from 'react-router'
import { useState } from 'react'
import { eventMedia } from '../../utils/eventMedia'
import type { EventDetails } from '../../types/event.types'
import { eventDate } from '../../utils/formatters'
import { buttonClass } from '../atoms/Button'

export function HeroCarousel({ events }: { events: EventDetails[] }) {
  const [current, setCurrent] = useState(0)
  const index = events.length ? current % events.length : 0
  const event = events[index]
  const media = event && eventMedia(event)
  const shift = (direction: number) => setCurrent((index + direction + events.length) % events.length)
  return <section className="hero" aria-label="Featured events" aria-roledescription="carousel">
    <img className="hero-image" src={media?.hero ?? '/events/colombo-live.webp'} alt="" fetchPriority="high" />
    <div className="hero-overlay" />
    <div className="site-container hero-content">
      <div className="hero-copy" aria-live="polite">
        {event && <span className="featured-tag"><Zap size={13} fill="currentColor" /> Featured event</span>}
        <h1>{event?.title ?? 'Find your next live event.'}</h1>
        {event && <>
          <div className="hero-meta"><span><CalendarDays size={17} />{eventDate(event.eventDate)}</span>
            <span><MapPin size={17} />{event.venue.name}, {event.venue.city}</span></div>
          <p>{event.description}</p>
          <div className="hero-actions">
            <Link className={buttonClass()} to={`/events/${event.id}`}>Buy Tickets <ArrowUpRight size={17} /></Link>
            <a className="hero-browse" href="#events">Browse all events <ChevronRight size={16} /></a>
          </div>
        </>}
      </div>
      {events.length > 1 && <div className="carousel-controls">
        <div className="carousel-dots">{events.map((item, itemIndex) =>
          <button key={item.id} type="button" className={itemIndex === index ? 'active' : ''} onClick={() => setCurrent(itemIndex)}
            aria-pressed={index === itemIndex} aria-label={`Show ${item.title}`} />)}</div>
        <div className="carousel-arrows">
          <button className="hero-arrow" aria-label="Previous featured event" onClick={() => shift(-1)}><ChevronLeft size={20} /></button>
          <button className="hero-arrow" aria-label="Next featured event" onClick={() => shift(1)}><ChevronRight size={20} /></button>
        </div>
      </div>}
    </div>
  </section>
}
