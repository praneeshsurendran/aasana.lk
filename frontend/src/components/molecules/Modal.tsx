import { useEffect, useId, useRef, type ReactNode } from 'react'
import { X } from 'lucide-react'

export function Modal({ title, onClose, children }: { title: string; onClose: () => void; children: ReactNode }) {
  const ref = useRef<HTMLDialogElement>(null)
  const id = useId()
  useEffect(() => {
    const dialog = ref.current
    dialog?.showModal()
    return () => dialog?.close()
  }, [])
  return <dialog className="modal" ref={ref} aria-labelledby={id} onCancel={event => { event.preventDefault(); onClose() }}>
    <div className="modal-header"><h2 id={id}>{title}</h2><button aria-label="Close dialog" onClick={onClose}><X size={22} /></button></div>
    {children}
  </dialog>
}
