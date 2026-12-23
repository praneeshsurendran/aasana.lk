import { useState } from 'react'

interface Point { label: string; shortLabel: string; value: number }

export function SalesBarChart({ points, format, empty }: { points: Point[]; format: (value: number) => string; empty: string }) {
  const [selected, setSelected] = useState<string | null>(null)
  const maxValue = Math.max(...points.map(point => point.value), 0)
  if (!maxValue) return <p className="empty-state">{empty}</p>
  const labelEvery = Math.max(1, Math.ceil(points.length / 7))
  const current = points.find(point => point.label === selected) ?? points.find(point => point.value === maxValue)
  return <>
    <p className="sales-chart-detail" aria-live="polite"><span>{current?.label}</span><strong>{format(current?.value ?? 0)}</strong></p>
    <div className="sales-chart-scroll">
      <div className="sales-chart">
        <div className="sales-scale" aria-hidden="true">
          <span>{format(maxValue)}</span><span>{format(maxValue / 2)}</span><span>{format(0)}</span>
        </div>
        <div className="sales-bars" style={{ minWidth: points.length * 8 }}>
          {points.map((point, index) => <div className="sales-bar-column" key={point.label}>
            <button type="button" aria-pressed={point.label === current?.label}
              aria-label={`${point.label}, ${format(point.value)}`} title={`${point.label} · ${format(point.value)}`}
              onClick={() => setSelected(point.label)}>
              <span style={{ height: `${point.value / maxValue * 100}%` }} />
            </button>
            {index % labelEvery === 0 && <span className="sales-axis-label" aria-hidden="true">{point.shortLabel}</span>}
          </div>)}
        </div>
      </div>
    </div>
  </>
}
