import { renderHook } from '@testing-library/react'
import { act, type ReactNode } from 'react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { afterEach, expect, it, vi } from 'vitest'
import { seatApi } from '../../../src/api/seat.api'
import { ApiError } from '../../../src/types/problemDetail.types'
import { useHoldSeats } from '../../../src/queries/useSeatQueries'

afterEach(() => vi.restoreAllMocks())

it('releases partial holds after a conflict and identifies the lost seat', async () => {
  vi.spyOn(seatApi, 'hold').mockImplementation(async input => {
    if (input.seatId === 'lost') throw new ApiError(409, 'Seat already held')
    return { ...input, seatLabel: 'A01', unitPrice: 2500, expiresAt: '2030-01-01T00:00:00Z', status: 'ACTIVE' }
  })
  const release = vi.spyOn(seatApi, 'release').mockResolvedValue()
  const client = new QueryClient()
  const wrapper = ({ children }: { children: ReactNode }) => <QueryClientProvider client={client}>{children}</QueryClientProvider>
  const { result } = renderHook(() => useHoldSeats('event'), { wrapper })
  await act(async () => {
    await expect(result.current.mutateAsync(['available', 'lost'])).resolves.toEqual({ acquired: [], failedSeatIds: ['lost'] })
  })
  expect(release).toHaveBeenCalledWith(expect.objectContaining({ seatId: 'available' }))
  client.clear()
})
