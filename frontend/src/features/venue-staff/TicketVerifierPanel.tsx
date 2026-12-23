import { CircleCheck, CircleX, TriangleAlert } from 'lucide-react'
import type { CheckIn } from '../../types/ticketAudit.types'
import { ApiError } from '../../types/problemDetail.types'

export function TicketVerifierPanel({ checked, error }: { checked?: CheckIn; error?: Error | null }) {
  if (checked) return <div className="verification valid" role="status"><CircleCheck size={29} />
    <div><h2>Valid ticket</h2><p>{checked.seatLabel} · Check-in recorded.</p></div></div>
  if (!error) return null
  const issue = error instanceof ApiError ? error.status : 0
  const conflict = issue === 409 && /already/i.test(error.message)
  const invalid = issue === 404 || issue === 400 || (issue === 409 && !conflict)
  return <div className={`verification ${conflict ? 'warn' : 'invalid'}`} role="alert">
    {conflict ? <TriangleAlert size={29} /> : <CircleX size={29} />}
    <div><h2>{conflict ? 'Already checked in' : invalid ? 'Invalid ticket' : 'Check-in failed'}</h2><p>{error.message}</p></div>
  </div>
}
