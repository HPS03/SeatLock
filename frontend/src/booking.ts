import { csrfHeaders } from './auth.ts'

export type Seat = { id: number; label: string; pricePaise: number; available: boolean }
export type Price = { basePaise: number; feePaise: number; totalPaise: number }
export type Hold = { seatId: number; expiresAt: string }
export type Receipt = { id: number; seatId: number; amountPaise: number; paymentStatus: string }
export class BookingError extends Error {}

export function secondsLeft(expiresAt: string, now = Date.now()) {
  return Math.max(0, Math.ceil((Date.parse(expiresAt) - now) / 1000)) || 0
}

const amount = (v: unknown) => Number.isSafeInteger(v) && Number(v) >= 0

async function request(path: string, body?: object, signal?: AbortSignal) {
  const headers = body ? await csrfHeaders() : new Headers()
  if (body) headers.set('Content-Type', 'application/json')
  const response = await fetch('/api/' + path, {
    method: body ? 'POST' : 'GET', headers, signal, cache: 'no-store',
    body: body ? JSON.stringify(body) : undefined,
  })
  if (response.status === 401 || response.status === 403) {
    throw new BookingError('Close this window and sign in before reserving a seat.')
  }
  if (response.status === 409) throw new BookingError(body && path === 'holds'
    ? 'This seat is no longer available. Refresh the seats and choose another.'
    : 'The hold or price changed. Refresh the quote before trying again.')
  if (response.status === 503) throw new BookingError('Reservations are temporarily unavailable. Please retry.')
  if (!response.ok) throw new BookingError('Request failed. Please retry.')
  return response.json()
}

export async function loadSeats(eventId: number, signal: AbortSignal): Promise<Seat[]> {
  const data = await request('events/' + eventId + '/seats', undefined, signal)
  if (!Array.isArray(data) || !data.every(s => Number.isSafeInteger(s?.id) && s.id > 0
    && typeof s.label === 'string' && amount(s.pricePaise) && typeof s.available === 'boolean')) {
    throw new BookingError('Seat data unavailable.')
  }
  return data
}

export async function reserve(seatId: number): Promise<Hold> {
  const data = await request('holds', { seatId })
  if (data?.seatId !== seatId || !secondsLeft(data.expiresAt)) throw new BookingError('Hold expired. Please refresh.')
  return data
}

export async function quote(seatId: number, signal: AbortSignal): Promise<Price> {
  const data = await request('bookings/quote?seatId=' + seatId, undefined, signal)
  if (!amount(data?.basePaise) || !amount(data.feePaise) || !amount(data.totalPaise)
    || data.totalPaise !== data.basePaise + data.feePaise) throw new BookingError('Invalid price. Refresh the quote.')
  return data
}

export async function confirmSeat(hold: Hold, price: Price): Promise<Receipt> {
  if (!secondsLeft(hold.expiresAt)) throw new BookingError('Hold expired.')
  const data = await request('bookings/confirm', { seatId: hold.seatId, expectedTotalPaise: price.totalPaise })
  if (data?.seatId !== hold.seatId || !Number.isSafeInteger(data.id) || !amount(data.amountPaise)
      || typeof data.paymentStatus !== 'string') throw new BookingError('Could not verify receipt. Retry confirmation.')
  return data
}
