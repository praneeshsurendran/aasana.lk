import { cloneElement, useId, type ReactElement } from 'react'

export function FormField({ label, hint, children }: {
  label: string
  hint?: string
  children: ReactElement<{ id?: string; 'aria-describedby'?: string }>
}) {
  const id = useId()
  const hintId = hint ? `${id}-hint` : undefined
  return <div className="form-field">
    <label htmlFor={id}>{label}</label>
    {cloneElement(children, { id, 'aria-describedby': hintId })}
    {hint && <small id={hintId}>{hint}</small>}
  </div>
}
