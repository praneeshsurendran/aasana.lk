import { act, render, screen } from '@testing-library/react'
import { afterEach, expect, it, vi } from 'vitest'
import { HoldCountdownTimer } from '../../../src/components/molecules/HoldCountdownTimer'

afterEach(() => vi.useRealTimers())

it('uses the server expiry and calls back at zero', () => {
  vi.useFakeTimers()
  const expiry = new Date(Date.now() + 2000).toISOString()
  const onExpire = vi.fn()
  render(<HoldCountdownTimer expiresAt={expiry} onExpire={onExpire} />)
  expect(screen.getByText('00:02')).toBeTruthy()
  act(() => { vi.advanceTimersByTime(2000) })
  expect(screen.getByText('00:00')).toBeTruthy()
  expect(onExpire).toHaveBeenCalledOnce()
})
