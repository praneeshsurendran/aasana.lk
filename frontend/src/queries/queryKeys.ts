import type { EventFilters, PageFilters } from '../types/event.types'

export const queryKeys = {
  events: ['events'] as const,
  organizerEvents: (filters: EventFilters) => ['events', 'owned', filters] as const,
  event: (id: string) => ['events', 'item', id] as const,
  marketplace: (filters: EventFilters) => ['events', 'marketplace', filters] as const,
  venues: (filters: PageFilters) => ['venues', filters] as const,
  seats: (eventId: string) => ['seats', eventId] as const,
  booking: (id: string) => ['booking', id] as const,
  myBookings: ['my-bookings'] as const,
  sales: (eventId: string, days: number) => ['sales', eventId, days] as const,
  tickets: ['tickets'] as const,
  qr: (id: string) => ['qr', id] as const,
  audit: ['audit'] as const,
  dlq: ['dlq'] as const,
  users: ['users'] as const,
  health: ['health'] as const,
}
