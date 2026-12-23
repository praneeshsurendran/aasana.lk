import type { EventDetails } from '../types/event.types'
import type { Category } from './constants'

export function eventMedia(event: EventDetails) {
  const title = event.title.toLowerCase()
  const category: Category = /cricket|rugby|football|sport/.test(title) ? 'Sports'
    : /theatre|dance|ballet|play/.test(title) ? 'Theatre'
    : /festival/.test(title) ? 'Festivals'
    : /comedy|stand.up/.test(title) ? 'Comedy'
    : /concert|music|orchestra|live/.test(title) ? 'Concerts' : 'All Events'
  const image = `/events/event-${category === 'Sports' ? 3 : category === 'Theatre' ? 2 : category === 'Concerts' ? 0 : 1}.webp`
  return { category, image, hero: category === 'Concerts' || category === 'Festivals' ? '/events/colombo-live.webp' : image }
}
