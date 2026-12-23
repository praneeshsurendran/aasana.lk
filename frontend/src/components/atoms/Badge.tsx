import type { ReactNode } from 'react'

export const Badge = ({ children, tone = 'neutral' }: { children: ReactNode; tone?: 'neutral' | 'blue' | 'rose' }) =>
  <span className={`badge badge--${tone}`}>{children}</span>
