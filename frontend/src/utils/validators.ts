import { z } from 'zod'

export const loginSchema = z.object({ email: z.email().max(255), password: z.string().min(1).max(72) })
export const registerSchema = loginSchema.extend({
  fullName: z.string().trim().min(1).max(150),
  password: z.string().min(12, 'Use at least 12 characters').refine(value => new TextEncoder().encode(value).length <= 72, 'Password must be at most 72 bytes'),
})
export const ticketCodeSchema = z.uuid()
export const eventSchema = z.object({
  title: z.string().trim().min(1).max(200), description: z.string().max(5000),
  venueId: z.uuid(), eventDate: z.iso.datetime(),
  status: z.enum(['DRAFT', 'PUBLISHED', 'CANCELLED']),
  ticketTiers: z.array(z.object({ id: z.uuid().optional(), name: z.string().trim().min(1).max(100), sectionCode: z.string().trim().min(1).max(40), price: z.number().nonnegative().max(9_999_999_999.99) })).max(200),
})
