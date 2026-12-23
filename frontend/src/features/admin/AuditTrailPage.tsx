import { useState } from 'react'
import { Button } from '../../components/atoms/Button'
import { Spinner } from '../../components/atoms/Spinner'
import { StatusPill } from '../../components/atoms/StatusPill'
import { DataTable, Pagination } from '../../components/organisms/DataTable'
import { Modal } from '../../components/molecules/Modal'
import { useAudit, useDlq } from '../../queries/useTicketAuditQueries'
import type { AuditLog, DlqRecord } from '../../types/ticketAudit.types'
import { eventDate, eventTime } from '../../utils/formatters'
import { DlqInspectorModal } from './DlqInspectorModal'

export default function AuditTrailPage() {
  const [page, setPage] = useState(0)
  const [dlqPage, setDlqPage] = useState(0)
  const [selected, setSelected] = useState<DlqRecord | null>(null)
  const [log, setLog] = useState<AuditLog | null>(null)
  const audit = useAudit(page)
  const dlq = useDlq(dlqPage)
  return <>
    <div className="page-heading"><h1>Audit trail</h1><p>Review booking activity and inspect failed messages.</p></div>
    <h2>Activity</h2>
    {audit.isPending ? <Spinner /> : audit.isError ? <p className="error-box" role="alert">{audit.error.message}</p> : <DataTable rows={audit.data.content} columns={[
      { label: 'Event type', cell: row => row.eventType },
      { label: 'Recorded at', cell: row => `${eventDate(row.createdAt)} · ${eventTime(row.createdAt)}` },
      { label: 'Correlation ID', cell: row => <code>{row.correlationId}</code> },
      { label: 'Details', cell: row => <Button variant="outline" onClick={() => setLog(row)}>Inspect</Button> },
    ]} />}
    <Pagination result={audit.data} busy={audit.isPlaceholderData} onChange={setPage} label="Audit log pages" />
    <h2 className="dashboard-section-title">Dead-letter queue</h2>
    {dlq.isPending ? <Spinner /> : dlq.isError ? <p className="error-box" role="alert">{dlq.error.message}</p> : <DataTable rows={dlq.data.content} columns={[
      { label: 'Queue', cell: row => row.originalTopic }, { label: 'Reason', cell: row => row.errorReason },
      { label: 'Status', cell: row => <StatusPill status={row.status} /> },
      { label: 'Details', cell: row => <Button variant="outline" onClick={() => setSelected(row)}>Inspect</Button> },
    ]} />}
    <Pagination result={dlq.data} busy={dlq.isPlaceholderData} onChange={setDlqPage} label="Dead-letter queue pages" />
    {selected && <DlqInspectorModal record={selected} onClose={() => setSelected(null)} />}
    {log && <Modal title={log.eventType} onClose={() => setLog(null)}><pre className="payload">{JSON.stringify(log.payload, null, 2)}</pre></Modal>}
  </>
}
