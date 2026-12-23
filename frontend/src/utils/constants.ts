export const categories = ['All Events', 'Concerts', 'Theatre', 'Sports', 'Comedy', 'Festivals'] as const
export type Category = typeof categories[number]
export const maxSeats = 10
export const roleNames = { ROLE_ATTENDEE: 'Attendee', ROLE_ORGANIZER: 'Organizer', ROLE_VENUE_STAFF: 'Venue staff', ROLE_ADMIN: 'Administrator' }
export const portal = { ROLE_ATTENDEE: '/my-tickets', ROLE_ORGANIZER: '/organizer', ROLE_VENUE_STAFF: '/gate', ROLE_ADMIN: '/admin' }
