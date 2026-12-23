import { LoaderCircle } from 'lucide-react'

export function Spinner({ label = 'Loading' }: { label?: string }) {
  return <div className="loading" role="status"><LoaderCircle size={19} className="animate-spin" />{label}</div>
}
