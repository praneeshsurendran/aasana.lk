import type { ComponentProps } from 'react'

export const Input = ({ className = '', ...props }: ComponentProps<'input'>) =>
  <input {...props} className={`field-input ${className}`} />
