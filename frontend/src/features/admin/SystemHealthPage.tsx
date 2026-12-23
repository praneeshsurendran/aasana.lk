import { Activity } from 'lucide-react'
import { StatusPill } from '../../components/atoms/StatusPill'
import { Button } from '../../components/atoms/Button'
import { useHealth } from '../../queries/useTicketAuditQueries'

export default function SystemHealthPage() {
  const health = useHealth()
  return <>
    <div className="page-heading"><h1>System health</h1><p>Availability reported by the configured API health endpoint.</p></div>
    <div className="panel health-panel"><Activity size={28} /><div><h2>API availability</h2>
      <p>{health.isError ? health.error.message : health.isPending ? 'Checking availability…' : <StatusPill status={health.data.status} />}</p></div>
      <Button variant="outline" disabled={health.isFetching} onClick={() => void health.refetch()}>Check now</Button></div>
  </>
}
