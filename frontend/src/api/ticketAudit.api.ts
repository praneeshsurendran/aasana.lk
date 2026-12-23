import { api } from './client'
import type { Page } from '../types/event.types'
import type { AuditLog, CheckIn, DlqRecord, Ticket } from '../types/ticketAudit.types'

export const ticketAuditApi = {
  tickets: async (page: number, signal?: AbortSignal) =>
    (await api.get<Page<Ticket>>('/api/tickets/me', { params: { page }, signal })).data,
  qr: async (id: string, signal?: AbortSignal) =>
    (await api.get<Blob>(`/api/tickets/${id}/qr`, { responseType: 'blob', signal })).data,
  checkIn: async (code: string) =>
    (await api.post<CheckIn>(`/api/tickets/${code}/check-in`)).data,
  audit: async (page: number, signal?: AbortSignal) =>
    (await api.get<Page<AuditLog>>('/api/audit/logs', { params: { page }, signal })).data,
  dlq: async (page: number, signal?: AbortSignal) =>
    (await api.get<Page<DlqRecord>>('/api/audit/dlq', { params: { page }, signal })).data,
  replay: async (id: string) =>
    (await api.post<DlqRecord>(`/api/audit/dlq/${id}/replay`)).data,
  health: async (signal?: AbortSignal) =>
    (await api.get<{ status: string }>('/actuator/health', { signal, skipSession: true })).data,
}
