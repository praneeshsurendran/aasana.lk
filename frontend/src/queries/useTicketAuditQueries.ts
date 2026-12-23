import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { authApi } from '../api/auth.api'
import { ticketAuditApi } from '../api/ticketAudit.api'
import type { Role } from '../types/auth.types'
import { queryKeys as key } from './queryKeys'

export const useTickets = (page: number) => useQuery({
  queryKey: [...key.tickets, page], queryFn: ({ signal }) => ticketAuditApi.tickets(page, signal), placeholderData: keepPreviousData,
})
export const useTicketQr = (id: string) => useQuery({ queryKey: key.qr(id), queryFn: ({ signal }) => ticketAuditApi.qr(id, signal) })
export const useCheckIn = () => useMutation({ mutationFn: ticketAuditApi.checkIn })
export const useAudit = (page: number) => useQuery({
  queryKey: [...key.audit, page], queryFn: ({ signal }) => ticketAuditApi.audit(page, signal), placeholderData: keepPreviousData,
})
export const useDlq = (page: number) => useQuery({
  queryKey: [...key.dlq, page], queryFn: ({ signal }) => ticketAuditApi.dlq(page, signal), placeholderData: keepPreviousData,
})
export function useReplay() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ticketAuditApi.replay,
    onSuccess: () => Promise.all([client.invalidateQueries({ queryKey: key.dlq }), client.invalidateQueries({ queryKey: key.audit })]),
  })
}
export const useUsers = (page: number) => useQuery({
  queryKey: [...key.users, page], queryFn: ({ signal }) => authApi.users(page, signal), placeholderData: keepPreviousData,
})
export function useRoleUpdate() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({ id, role }: { id: string; role: Role }) => authApi.role(id, role),
    onSuccess: () => client.invalidateQueries({ queryKey: key.users }),
  })
}
export const useHealth = () => useQuery({ queryKey: key.health, queryFn: ({ signal }) => ticketAuditApi.health(signal), refetchInterval: 30_000 })
