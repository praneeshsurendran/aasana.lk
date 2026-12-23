import { Ticket } from 'lucide-react'
import type { ReactNode } from 'react'

export function AuthLayout({ title, children }: { title: string; children: ReactNode }) {
  return <div className="auth-page">
    <aside className="auth-art" aria-hidden="true"><img src="/events/colombo-live.webp" alt="" /></aside>
    <section className="auth-content"><div className="auth-panel">
      <span className="brand-mark"><Ticket size={22} /></span><h1>{title}</h1>{children}
    </div></section>
  </div>
}
