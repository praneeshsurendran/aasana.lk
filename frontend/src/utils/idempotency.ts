export function checkoutSignature(eventId: string, seats: readonly string[]) {
  return JSON.stringify([eventId, [...new Set(seats)].sort()])
}

export function checkoutKey(eventId: string, seats: readonly string[], previous?: { signature: string; key: string }) {
  const signature = checkoutSignature(eventId, seats)
  return previous?.signature === signature ? previous : { signature, key: crypto.randomUUID() }
}
