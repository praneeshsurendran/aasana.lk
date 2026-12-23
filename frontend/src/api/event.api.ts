import { api } from './client'
import type { EventDetails, EventFilters, EventInput, Page, PageFilters, Venue } from '../types/event.types'

export const eventApi = {
  mine: async (filters: EventFilters, signal?: AbortSignal) =>
    (await api.get<Page<EventDetails>>('/api/events/mine', { params: filters, signal })).data,
  list: async (filters: EventFilters, signal?: AbortSignal) =>
    (await api.get<Page<EventDetails>>('/api/events', { params: filters, signal, skipSession: true })).data,
  get: async (id: string, signal?: AbortSignal) =>
    (await api.get<EventDetails>(`/api/events/${id}`, { signal, skipSession: true })).data,
  venues: async (filters: PageFilters, signal?: AbortSignal) =>
    (await api.get<Page<Venue>>('/api/venues', { params: filters, signal, skipSession: true })).data,
  save: async (input: EventInput, id?: string) =>
    id ? (await api.put<EventDetails>(`/api/events/${id}`, input)).data
    : (await api.post<EventDetails>('/api/events', input)).data,
}
