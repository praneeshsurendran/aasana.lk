export interface Ticket {
  id: string; bookingId: string; eventId: string; seatId: string; seatLabel: string; ticketCode: string
  status: 'ISSUED' | 'CHECKED_IN' | 'CANCELLED'; createdAt: string; checkedInAt: string | null; qrCodeUrl: string
}
export interface CheckIn { ticketId: string; eventId: string; seatLabel: string; status: Ticket['status']; checkedInAt: string }
export interface AuditLog {
  id: string; eventId: string; eventType: string; aggregateId: string; correlationId: string
  payload: unknown; createdAt: string
}
export interface DlqRecord {
  id: string; originalTopic: string; payload: unknown; errorReason: string; correlationId: string
  status: 'PENDING' | 'REPLAY_PENDING' | 'REPLAYED'; createdAt: string; replayedAt: string | null
}
