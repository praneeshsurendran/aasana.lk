import { useState } from 'react'
import { Armchair, ArrowLeft, Clock3, RefreshCw, Ticket, TrendingUp } from 'lucide-react'
import { Link, useParams } from 'react-router'
import { Button } from '../../components/atoms/Button'
import { Spinner } from '../../components/atoms/Spinner'
import { useEventSales } from '../../queries/useBookingQueries'
import { useSeats } from '../../queries/useSeatQueries'
import type { PeakHour } from '../../types/sales.types'
import type { Seat } from '../../types/seat.types'
import { money } from '../../utils/formatters'
import { SalesBarChart } from './SalesBarChart'

const counts = new Intl.NumberFormat('en-LK', { maximumFractionDigits: 0 })
const compact = new Intl.DateTimeFormat('en-LK', { month: 'short', day: 'numeric', timeZone: 'UTC' })
const longDate = new Intl.DateTimeFormat('en-LK', { year: 'numeric', month: 'short', day: 'numeric', timeZone: 'UTC' })
const hours = (hour: number) => `${String(hour % 24).padStart(2, '0')}:00`
const hourRange = (hour: number) => `${hours(hour)}–${hours(hour + 1)}`
const shortDay = (date: string) => compact.format(new Date(date))
const fullDay = (date: string) => longDate.format(new Date(date))

function Peak({ title, value, metric }: { title: string; value: PeakHour | null; metric: 'tickets' | 'revenue' }) {
  return <div className="sales-peak">
    <Clock3 size={20} />
    <div><h3>{title}</h3>{value ? <>
      <strong>{hourRange(value.hour)} · {fullDay(value.date)}</strong>
      <p>{metric === 'tickets' ? `${counts.format(value.totals.tickets)} tickets` : money(value.totals.revenue)}</p>
    </> : <p>No confirmed sales in this period.</p>}</div>
  </div>
}

function SeatOccupancy({ seats }: { seats: Seat[] }) {
  const sections = new Map<string, { available: number; held: number; booked: number }>()
  for (const seat of seats) {
    const row = sections.get(seat.sectionCode) ?? { available: 0, held: 0, booked: 0 }
    if (seat.status === 'BOOKED') row.booked++
    else if (seat.status === 'HELD') row.held++
    else row.available++
    sections.set(seat.sectionCode, row)
  }
  return <div className="sales-occupancy">
    <div className="seat-legend">
      {Object.entries({ available: 'Available', held: 'Held', booked: 'Booked' }).map(([status, label]) =>
        <span key={status}><i className={`sales-seat--${status}`} />{label}</span>)}
    </div>
    {[...sections].sort(([a], [b]) => a.localeCompare(b)).map(([section, status]) => {
      const total = status.booked + status.held + status.available
      return <div className="sales-section" key={section}>
        <div><strong>{section}</strong><span>{status.booked} of {total} booked</span></div>
        <div className="sales-seat-bar" role="img"
          aria-label={`${section}: ${status.available} available, ${status.held} held, ${status.booked} booked`}>
          {Object.entries(status).map(([name, count]) =>
            <span key={name} className={`sales-seat--${name}`} style={{ flexGrow: count }} title={`${count} ${name}`} />)}
        </div>
      </div>
    })}
    {!sections.size && <p className="empty-state">No seats configured for this event.</p>}
  </div>
}

export default function EventSalesPage() {
  const { id = '' } = useParams()
  const [days, setDays] = useState(30)
  const [metric, setMetric] = useState<'tickets' | 'revenue'>('revenue')
  const sales = useEventSales(id, days)
  const seats = useSeats(sales.data?.eventId ?? '')
  const data = sales.data
  return <>
    <Link to="/organizer" className="back-link"><ArrowLeft size={16} /> My events</Link>
    <div className="page-heading split-heading"><div><h1>{data?.eventTitle ?? 'Event sales'}</h1><p>Confirmed bookings · Sri Lanka time</p></div>
      <div className="inline-actions">
        <label className="sales-period"><span>Sales period</span><select className="field-input" value={days}
          onChange={event => setDays(Number(event.target.value))}>
          <option value={7}>Last 7 days</option><option value={30}>Last 30 days</option><option value={90}>Last 90 days</option>
        </select></label>
        <Button aria-label="Refresh sales and seating" variant="outline" disabled={sales.isFetching} onClick={() => {
          void sales.refetch()
          if (data) void seats.refetch()
        }}><RefreshCw size={16} /> Refresh</Button>
      </div>
    </div>
    {sales.isPending && <Spinner label="Loading event sales" />}
    {sales.isError && <p className="error-box" role="alert">{sales.error.message}</p>}
    {data && <>
      <div className="sales-kpis">
        <div className="panel"><TrendingUp size={21} /><span>Gross booking value</span><strong>{money(data.totals.revenue)}</strong></div>
        <div className="panel"><Ticket size={21} /><span>Tickets sold</span><strong>{counts.format(data.totals.tickets)}</strong></div>
        <div className="panel"><Armchair size={21} /><span>Confirmed bookings</span><strong>{counts.format(data.totals.bookings)}</strong></div>
        <div className="panel"><TrendingUp size={21} /><span>Average booking value</span><strong>{money(data.totals.bookings ? data.totals.revenue / data.totals.bookings : 0)}</strong></div>
      </div>
      <section className="panel sales-panel">
        <div className="split-heading"><div><h2>Daily sales</h2><p>{fullDay(data.from)} – {fullDay(data.through)}</p></div>
          <div className="inline-actions" aria-label="Daily sales metric">
            <Button variant={metric === 'revenue' ? 'secondary' : 'outline'} aria-pressed={metric === 'revenue'} onClick={() => setMetric('revenue')}>Booking value</Button>
            <Button variant={metric === 'tickets' ? 'secondary' : 'outline'} aria-pressed={metric === 'tickets'} onClick={() => setMetric('tickets')}>Tickets</Button>
          </div>
        </div>
        <SalesBarChart key={`${days}-${metric}`} points={data.daily.map(day => ({
          label: fullDay(day.date), shortLabel: shortDay(day.date), value: day.totals[metric],
        }))} format={metric === 'revenue' ? money : counts.format} empty="No sales to chart for this metric in this period." />
      </section>
      <section className="panel sales-panel">
        <h2>Sales by time of day</h2><p>Tickets sold by hour across the selected period.</p>
        <div className="sales-peaks"><Peak title="Peak ticket sales" value={data.peakHour} metric="tickets" />
          <Peak title="Peak booking value" value={data.peakRevenueHour} metric="revenue" /></div>
        <SalesBarChart key={days} points={data.hourly.map(hour => ({
          label: hourRange(hour.hour), shortLabel: hours(hour.hour), value: hour.totals.tickets,
        }))} format={counts.format} empty="No confirmed tickets in this period." />
      </section>
      <section className="panel sales-panel">
        <h2>Live seat occupancy</h2><p>Current inventory by section.</p>
        {seats.isPending ? <Spinner label="Loading seat occupancy" /> : seats.isError
          ? <p className="error-box" role="alert">{seats.error.message}</p>
          : <SeatOccupancy seats={seats.data} />}
      </section>
    </>}
  </>
}
