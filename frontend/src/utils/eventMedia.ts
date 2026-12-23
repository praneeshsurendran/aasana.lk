import type { EventCategory, EventDetails } from '../types/event.types'
import type { Category } from './constants'

export const categoryLabels = {
  CONCERTS: 'Concerts', THEATRE: 'Theatre', SPORTS: 'Sports', COMEDY: 'Comedy', FESTIVALS: 'Festivals', OTHER: 'All Events',
} as const satisfies Record<EventCategory, Category>

export function eventMedia(event: EventDetails) {
  const category = categoryLabels[event.category] ?? 'All Events'
  const image = `/events/event-${category === 'Sports' ? 3 : category === 'Theatre' ? 2 : category === 'Concerts' ? 0 : 1}.webp`
  return { category, image, hero: category === 'Concerts' || category === 'Festivals' ? '/events/colombo-live.webp' : image }
}
