import { Camera, ScanLine } from 'lucide-react'
import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Button } from '../../components/atoms/Button'
import { Input } from '../../components/atoms/Input'
import { FormField } from '../../components/molecules/FormField'
import { useCheckIn } from '../../queries/useTicketAuditQueries'
import { ticketCodeSchema } from '../../utils/validators'
import { TicketVerifierPanel } from './TicketVerifierPanel'

export default function GateCheckInPage() {
  const [code, setCode] = useState('')
  const [error, setError] = useState('')
  const [camera, setCamera] = useState(false)
  const video = useRef<HTMLVideoElement>(null)
  const checkIn = useCheckIn()
  useEffect(() => {
    if (!camera || !video.current) return
    let cancelled = false
    let stop: (() => void) | undefined
    const element = video.current
    void import('@zxing/browser').then(async ({ BrowserQRCodeReader }) => {
      if (cancelled) return
      const controls = await new BrowserQRCodeReader().decodeFromVideoDevice(undefined, element, (result, _, scanner) => {
        if (!result || cancelled) return
        scanner.stop()
        setCode(result.getText())
        setCamera(false)
      })
      stop = () => controls.stop()
      if (cancelled) stop()
    }).catch(() => {
      if (!cancelled) { setError('Camera unavailable. Enter the ticket code instead.'); setCamera(false) }
    })
    return () => { cancelled = true; stop?.() }
  }, [camera])
  function verify(event: FormEvent) {
    event.preventDefault()
    setCamera(false)
    checkIn.reset()
    const result = ticketCodeSchema.safeParse(code.trim())
    if (!result.success) { setError('Enter a valid ticket code.'); return }
    setError('')
    checkIn.mutate(result.data)
  }
  return <>
    <div className="page-heading"><h1>Gate check-in</h1><p>Scan a ticket QR code or enter its code to verify admission.</p></div>
    <div className="panel checkout-panel">
      <form className="form-stack" onSubmit={verify}>
        <FormField label="Ticket code"><Input value={code} onChange={event => setCode(event.target.value)} required /></FormField>
        <div className="inline-actions">
          <Button type="submit" disabled={checkIn.isPending}><ScanLine size={17} /> {checkIn.isPending ? 'Verifying…' : 'Verify & check in'}</Button>
          <Button variant="outline" onClick={() => { setError(''); setCamera(!camera) }}><Camera size={16} />{camera ? 'Stop camera' : 'Scan QR'}</Button>
        </div>
      </form>
      {camera && <video ref={video} className="scan-video" muted playsInline aria-label="Ticket scanner camera" />}
      {error && <p className="error-box" role="alert">{error}</p>}
      <TicketVerifierPanel checked={checkIn.data} error={checkIn.error} />
    </div>
  </>
}
