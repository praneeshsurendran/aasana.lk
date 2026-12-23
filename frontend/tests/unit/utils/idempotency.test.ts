import { describe, expect, it } from 'vitest'
import { checkoutKey } from '../../../src/utils/idempotency'

describe('checkout idempotency', () => {
  it('reuses a UUIDv4 when the same seats are retried in another order', () => {
    const first = checkoutKey('event', ['3', '1'])
    expect(first.key).toMatch(/^[\da-f]{8}-[\da-f]{4}-4[\da-f]{3}-[89ab][\da-f]{3}-[\da-f]{12}$/)
    expect(checkoutKey('event', ['1', '3'], first)).toEqual(first)
  })
  it('uses a new key when the event or selected seats change', () => {
    const first = checkoutKey('event', ['1'])
    expect(checkoutKey('event', ['2'], first).key).not.toBe(first.key)
    expect(checkoutKey('other', ['1'], first).key).not.toBe(first.key)
  })
})
