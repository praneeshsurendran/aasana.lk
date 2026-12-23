import { money } from '../../utils/formatters'

export function PriceTag({ price, from = false }: { price: number | null; from?: boolean }) {
  return <span className="price-tag">{price === null ? 'Pricing to be announced' : <>{from && <small>From </small>}{money(price)}</>}</span>
}
