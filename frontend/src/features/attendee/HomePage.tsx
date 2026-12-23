import { ArrowRight, CalendarDays, Clapperboard, Flame, LayoutGrid, Mic2, Music2, PartyPopper, Trophy } from 'lucide-react'
import { useSearchParams, Link } from 'react-router'
import { useMarketplace } from '../../queries/useEventQueries'
import { HeroCarousel } from '../../components/organisms/HeroCarousel'
import { EventCard } from '../../components/organisms/EventCard'
import { SearchBar } from '../../components/molecules/SearchBar'
import { Spinner } from '../../components/atoms/Spinner'
import { Button } from '../../components/atoms/Button'
import { categories, type Category } from '../../utils/constants'
import { eventMedia } from '../../utils/eventMedia'

const icons = [LayoutGrid, Music2, Clapperboard, Trophy, Mic2, PartyPopper]

export default function HomePage() {
  const [params, setParams] = useSearchParams()
  const query = params.get('q') ?? ''
  const chosen = params.get('category')
  const category = categories.includes(chosen as Category) ? chosen as Category : 'All Events'
  const filtering = Boolean(query || category !== 'All Events')
  const events = useMarketplace()
  const list = events.data?.pages.flatMap(page => page.content) ?? []
  const term = query.trim().toLowerCase()
  const filtered = list.filter(event => {
    const media = eventMedia(event)
    return (category === 'All Events' || media.category === category)
      && [event.title, event.description, event.venue.name, event.venue.city].some(value => value?.toLowerCase().includes(term))
  })
  const featured = list.slice(0, 4)
  const upcoming = list.slice(4).sort((a, b) => a.eventDate.localeCompare(b.eventDate))
  return <>
    <HeroCarousel events={list.slice(0, 3)} />
    <div className="site-container marketplace">
      <div className="discover-bar" id="event-search">
        <SearchBar key={query} query={query} onSearch={value => setParams(previous => {
          const next = new URLSearchParams(previous)
          if (value) next.set('q', value)
          else next.delete('q')
          return next
        }, { preventScrollReset: true })} />
        <div className="category-row" aria-label="Event categories">
          {categories.map((item, index) => {
            const Icon = icons[index]!
            return <button type="button" key={item} aria-pressed={category === item} className={`category-pill ${category === item ? 'category-active' : ''}`}
              onClick={() => setParams(previous => {
                const next = new URLSearchParams(previous)
                if (item === 'All Events') next.delete('category')
                else next.set('category', item)
                return next
              }, { preventScrollReset: true })}><Icon size={16} />{item}</button>
          })}
        </div>
      </div>
      <section className="market-section" id="events" aria-label={filtering ? 'Event results' : 'Trending now'}>
        <div className="section-heading">
          <div><h2>{filtering ? <><LayoutGrid />{query ? 'Search Results' : category}</> : <><Flame className="trend-icon" /> Featured Events</>}</h2>
            <p>{filtering ? `${filtered.length} ${filtered.length === 1 ? 'event' : 'events'}${query ? ` for “${query}”` : ''}` : 'Browse events across Sri Lanka.'}</p></div>
          {!filtering && upcoming.length > 0 && <a className="text-link view-all" href="#upcoming">View all events <ArrowRight size={16} /></a>}
        </div>
        {events.isPending ? <Spinner label="Loading events" /> : events.isError
          ? <div className="panel empty-state" role="alert"><p>{events.error.message}</p><Button onClick={() => void events.refetch()}>Try again</Button></div>
          : filtered.length ? <div className="event-grid">{(filtering ? filtered : featured).map(event => <EventCard key={event.id} event={event} />)}</div>
          : <div className="panel empty-state"><p>{events.hasNextPage ? 'No events match within the loaded results.' : 'No events match your search.'}</p><Link to="/" className="text-link">Clear filters</Link></div>}
      </section>
      {!filtering && upcoming.length > 0 && <section className="market-section" id="upcoming">
        <div className="section-heading"><div><h2><CalendarDays /> Upcoming Events</h2><p>Plan your next day or night out.</p></div></div>
        <div className="event-grid">{upcoming.map(event => <EventCard key={event.id} event={event} />)}</div>
      </section>}
      {events.hasNextPage && <div className="market-section flex justify-center">
        <Button variant="outline" disabled={events.isFetchingNextPage} onClick={() => void events.fetchNextPage()}>
          {events.isFetchingNextPage ? 'Loading events…' : 'Load more events'}
        </Button>
      </div>}
    </div>
  </>
}
