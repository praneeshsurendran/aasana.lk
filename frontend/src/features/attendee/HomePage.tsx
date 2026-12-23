import { ArrowRight, CalendarDays, Clapperboard, Flame, LayoutGrid, Mic2, Music2, PartyPopper, Trophy } from 'lucide-react'
import { useSearchParams, Link } from 'react-router'
import { marketplacePageSize, useMarketplace } from '../../queries/useEventQueries'
import { HeroCarousel } from '../../components/organisms/HeroCarousel'
import { EventCard } from '../../components/organisms/EventCard'
import { SearchBar } from '../../components/molecules/SearchBar'
import { Spinner } from '../../components/atoms/Spinner'
import { Button } from '../../components/atoms/Button'
import { Pagination } from '../../components/organisms/DataTable'
import { categories, type Category } from '../../utils/constants'
import { categoryLabels } from '../../utils/eventMedia'
import type { EventCategory } from '../../types/event.types'

const icons = [LayoutGrid, Music2, Clapperboard, Trophy, Mic2, PartyPopper]
const categoryCodes = Object.keys(categoryLabels) as EventCategory[]

export default function HomePage() {
  const [params, setParams] = useSearchParams()
  const query = (params.get('q') ?? '').trim().slice(0, 200)
  const chosen = params.get('category')
  const category = categories.includes(chosen as Category) ? chosen as Category : 'All Events'
  const categoryCode = category === 'All Events' ? undefined : categoryCodes.find(code => categoryLabels[code] === category)
  const requestedPage = Number(params.get('page') ?? 1)
  const page = Number.isSafeInteger(requestedPage) && requestedPage > 0 ? requestedPage - 1 : 0
  const filtering = Boolean(query || categoryCode)
  const events = useMarketplace({ status: 'PUBLISHED', search: query || undefined, category: categoryCode, page, size: marketplacePageSize })
  const list = events.data?.content ?? []
  const showFeatured = !filtering && page === 0
  const main = showFeatured ? list.slice(0, 4) : list
  const upcoming = showFeatured ? list.slice(4) : []
  const total = events.data?.totalElements

  function filter(name: 'q' | 'category', value: string) {
    setParams(previous => {
      const next = new URLSearchParams(previous)
      if (value) next.set(name, value)
      else next.delete(name)
      next.delete('page')
      return next
    }, { preventScrollReset: true })
  }

  function showPage(nextPage: number) {
    setParams(previous => {
      const next = new URLSearchParams(previous)
      if (nextPage) next.set('page', String(nextPage + 1))
      else next.delete('page')
      return next
    }, { preventScrollReset: true })
    document.getElementById('events')?.scrollIntoView({ block: 'start' })
  }

  return <>
    <HeroCarousel events={list.slice(0, 3)} />
    <div className="site-container marketplace">
      <div className="discover-bar" id="event-search">
        <SearchBar key={query} query={query} onSearch={value => filter('q', value)} />
        <div className="category-row" aria-label="Event categories">
          {categories.map((item, index) => {
            const Icon = icons[index]!
            return <button type="button" key={item} aria-pressed={category === item} className={`category-pill ${category === item ? 'category-active' : ''}`}
              onClick={() => filter('category', item === 'All Events' ? '' : item)}><Icon size={16} />{item}</button>
          })}
        </div>
      </div>
      <section className="market-section" id="events" aria-label={filtering ? 'Event results' : 'Events'}>
        <div className="section-heading">
          <div><h2>{filtering ? <><LayoutGrid />{query ? 'Search Results' : category}</> : showFeatured
            ? <><Flame className="trend-icon" /> Featured Events</> : <><CalendarDays /> Events</>}</h2>
            <p>{total === undefined ? 'Browse events across Sri Lanka.' :
              `${total} ${total === 1 ? 'event' : 'events'}${query ? ` for “${query}”` : ''}`}</p></div>
          {upcoming.length > 0 && <a className="text-link view-all" href="#upcoming">Upcoming events <ArrowRight size={16} /></a>}
        </div>
        {events.isPending ? <Spinner label="Loading events" /> : events.isError
          ? <div className="panel empty-state" role="alert"><p>{events.error.message}</p><Button onClick={() => void events.refetch()}>Try again</Button></div>
          : main.length ? <div className="event-grid">{main.map(event => <EventCard key={event.id} event={event} />)}</div>
          : <div className="panel empty-state">
              <p>{page && total ? 'No events on this page.' : filtering ? 'No events match your search.' : 'No published events yet.'}</p>
              {filtering && !total && <Link to="/" className="text-link">Clear filters</Link>}
            </div>}
      </section>
      {upcoming.length > 0 && <section className="market-section" id="upcoming">
        <div className="section-heading"><div><h2><CalendarDays /> Upcoming Events</h2><p>Plan your next day or night out.</p></div></div>
        <div className="event-grid">{upcoming.map(event => <EventCard key={event.id} event={event} />)}</div>
      </section>}
      <Pagination result={events.data} onChange={showPage} label="Marketplace event pages" />
    </div>
  </>
}
