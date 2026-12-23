export function StatusPill({ status }: { status: string }) {
  const tone = ['UP', 'ISSUED', 'CONFIRMED', 'PUBLISHED', 'REPLAYED', 'CHECKED_IN'].includes(status) ? 'green'
    : ['FAILED', 'CANCELLED', 'DOWN'].includes(status) ? 'red'
    : status.includes('PENDING') ? 'amber' : 'neutral'
  return <span className={`status status--${tone}`}>{status.replaceAll('_', ' ').toLowerCase()}</span>
}
