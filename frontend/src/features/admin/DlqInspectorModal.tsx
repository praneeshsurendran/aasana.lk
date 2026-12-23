import { Button } from '../../components/atoms/Button'
import { Modal } from '../../components/molecules/Modal'
import { StatusPill } from '../../components/atoms/StatusPill'
import { useReplay } from '../../queries/useTicketAuditQueries'
import type { DlqRecord } from '../../types/ticketAudit.types'

export function DlqInspectorModal({ record, onClose }: { record: DlqRecord; onClose: () => void }) {
  const replay = useReplay()
  const current = replay.data ?? record
  return <Modal title="Dead-letter message" onClose={onClose}>
    <div className="form-stack">
      <StatusPill status={current.status} /><p>{current.errorReason}</p>
      <p>Correlation ID <code>{current.correlationId}</code></p>
      <pre className="payload">{JSON.stringify(current.payload, null, 2)}</pre>
      {replay.isError && <div className="error-box" role="alert">{replay.error.message}</div>}
      <Button disabled={replay.isPending || current.status !== 'PENDING'} onClick={() => replay.mutate(record.id)}>
        {replay.isPending ? 'Requesting replay…' : 'Replay message'}
      </Button>
    </div>
  </Modal>
}
