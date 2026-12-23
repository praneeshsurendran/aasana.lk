export type EventStatus = 'DRAFT' | 'PUBLISHED' | 'CANCELLED'
export interface Page<T> { content: T[]; page: number; size: number; totalElements: number; totalPages: number }
export type EventCategory = 'CONCERTS' | 'THEATRE' | 'SPORTS' | 'COMEDY' | 'FESTIVALS' | 'OTHER'
export interface PageFilters { page?: number; size?: number; search?: string }
export interface Venue { id: string; name: string; city: string; capacity: number }
export interface TicketTier { id: string; name: string; price: number; sectionCode: string }
export interface EventDetails {
  id: string; venue: Venue; title: string; description: string | null; eventDate: string
  status: EventStatus; category: EventCategory; organizerId: string; createdAt: string; ticketTiers: TicketTier[]
}
export interface EventInput {
  venueId: string; title: string; description: string; eventDate: string
  status: EventStatus; ticketTiers: (Omit<TicketTier, 'id'> & { id?: string })[]
}
export interface EventFilters extends PageFilters { status?: EventStatus; category?: EventCategory }
