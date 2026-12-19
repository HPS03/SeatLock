import { csrfHeaders } from './auth.ts'
import type { Show } from './events'
import type { Seat } from './booking'

export type Venue = { id: number; name: string; city: string }
export class AdminError extends Error {}

export function toPaise(input: string) {
  if (!/^\d+(\.\d{1,2})?$/.test(input)) throw new AdminError('Enter a price with up to two decimal places.')
  const [whole, fraction = ''] = input.split('.')
  const value = Number(whole + fraction.padEnd(2, '0'))
  if (!Number.isSafeInteger(value)) throw new AdminError('Price is too large.')
  return value
}

export function startInIndia(input: string) {
  const date = new Date(input + ':00+05:30')
  if (!Number.isFinite(date.getTime()) || date.getTime() <= Date.now()) {
    throw new AdminError('Choose a future date and time in India.')
  }
  return date.toISOString()
}

async function adminRequest(path: string, body?: object, signal?: AbortSignal) {
  const headers = body ? await csrfHeaders() : new Headers()
  if (body) headers.set('Content-Type', 'application/json')
  const response = await fetch('/api/admin/' + path, {
    method: body ? 'POST' : 'GET', signal, headers, cache: 'no-store',
    body: body ? JSON.stringify(body) : undefined,
  })
  if ([401, 403].includes(response.status)) throw new AdminError('Sign in with a current admin account.')
  if (response.status === 409) throw new AdminError('That seat already exists or the event has started.')
  if (response.status === 400) throw new AdminError('Check the form values and try again.')
  if (!response.ok) throw new AdminError('Request failed. Refresh the list before retrying.')
  const result = await response.json()
  if (body && !Number.isSafeInteger(result?.id)) throw new AdminError('Refresh to verify the saved record.')
  return result
}

export async function listVenues(signal: AbortSignal): Promise<Venue[]> {
  const data = await adminRequest('venues', undefined, signal)
  if (!Array.isArray(data) || !data.every(v => Number.isSafeInteger(v?.id)
    && typeof v.city === 'string' && typeof v.name === 'string')) throw new AdminError('Invalid venue list.')
  return data
}

export function createVenue(name: string, city: string): Promise<Venue> {
  return adminRequest('venues', { name: name.trim(), city: city.trim() })
}

export function createEvent(title: string, venueId: number, start: string): Promise<Show> {
  return adminRequest('events', { title: title.trim(), venueId, startsAt: startInIndia(start) })
}

export function createSeat(eventId: number, label: string, price: string): Promise<Omit<Seat, 'available'>> {
  return adminRequest('events/' + eventId + '/seats', { label: label.trim(), pricePaise: toPaise(price) })
}
