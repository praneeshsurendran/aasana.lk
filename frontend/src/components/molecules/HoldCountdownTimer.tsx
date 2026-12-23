import { Clock3 } from 'lucide-react'
import { useEffect, useState } from 'react'

export function remainingSeconds(until: number, now = Date.now()) {
  return Math.max(0, Math.ceil((until - now) / 1000))
}

export function HoldCountdownTimer({ expiresAt, onExpire }: { expiresAt: string; onExpire: () => void }) {
  const until = Date.parse(expiresAt)
  const [seconds, setSeconds] = useState(() => remainingSeconds(until))
  useEffect(() => {
    function tick() {
      const next = remainingSeconds(until)
      setSeconds(next)
      if (!next) { window.clearInterval(timer); onExpire() }
    }
    const timer = window.setInterval(tick, 500)
    tick()
    return () => window.clearInterval(timer)
  }, [until, onExpire])
  return <div className="hold-timer" role="timer" aria-label="Time remaining on your seat hold">
    <Clock3 size={17} /><span>Seats held for</span>
    <strong>{String(Math.floor(seconds / 60)).padStart(2, '0')}:{String(seconds % 60).padStart(2, '0')}</strong>
  </div>
}
