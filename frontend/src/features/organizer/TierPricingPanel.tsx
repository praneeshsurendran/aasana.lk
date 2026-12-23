import { Plus, Trash2 } from 'lucide-react'
import { Button } from '../../components/atoms/Button'
import { Input } from '../../components/atoms/Input'
import type { EventInput } from '../../types/event.types'

type Tier = EventInput['ticketTiers'][number]
export type EditableTier = Tier & { rowId: string }

export function TierPricingPanel({ tiers, onChange }: { tiers: EditableTier[]; onChange: (tiers: EditableTier[]) => void }) {
  function update(index: number, patch: Partial<Tier>) {
    onChange(tiers.map((tier, row) => row === index ? { ...tier, ...patch } : tier))
  }
  return <fieldset className="tier-editor">
    <legend>Ticket tiers</legend>
    {tiers.map((tier, index) => <div className="tier-editor-row" key={tier.rowId}>
      <Input aria-label={`Tier ${index + 1} name`} placeholder="Tier name" value={tier.name} maxLength={100} required onChange={event => update(index, { name: event.target.value })} />
      <Input aria-label={`Tier ${index + 1} section code`} placeholder="Section code" value={tier.sectionCode} maxLength={40} required onChange={event => update(index, { sectionCode: event.target.value })} />
      <Input aria-label={`Tier ${index + 1} price in LKR`} type="number" min="0" step=".01" value={tier.price} required onChange={event => update(index, { price: Number(event.target.value) })} />
      <Button aria-label={`Remove tier ${index + 1}`} variant="ghost" onClick={() => onChange(tiers.filter((_, row) => row !== index))}><Trash2 size={16} /></Button>
    </div>)}
    <Button variant="outline" onClick={() => onChange([...tiers, { rowId: crypto.randomUUID(), name: '', sectionCode: '', price: 0 }])}><Plus size={16} /> Add tier</Button>
  </fieldset>
}
