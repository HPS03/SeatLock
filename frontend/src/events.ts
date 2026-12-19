export type Show = {
  id: number
  title: string
  startsAt: string
  venueId: number
  venueName: string
  city: string
}

export type EventPage = { items: Show[]; page: number; size: number; total: number }

function validShow(value: unknown): value is Show {
  if (!value || typeof value !== 'object') return false
  const show = value as Partial<Show>
  return Number.isSafeInteger(show.id) && Number.isSafeInteger(show.venueId)
    && [show.title, show.venueName, show.city].every(v => typeof v === 'string')
    && typeof show.startsAt === 'string' && Number.isFinite(Date.parse(show.startsAt))
}

export async function loadEvents(page: number, signal: AbortSignal): Promise<EventPage> {
  const response = await fetch('/api/events?page=' + page + '&size=8', { signal })
  if (!response.ok) throw new Error('Event service returned ' + response.status)
  const data = await response.json()
  if (!data || data.page !== page || !Number.isSafeInteger(data.total) || data.total < 0
    || !Number.isSafeInteger(data.size) || data.size < 1
    || !Array.isArray(data.items) || !data.items.every(validShow)) {
    throw new Error('Invalid event response')
  }
  return data
}

export async function loadDetails(id: number, signal: AbortSignal) {
  const path = '/api/events/' + id
  const response = await fetch(path, { signal })
  if (!response.ok) throw new Error('Could not load event')
  const show = await response.json()
  if (!validShow(show) || show.id !== id) throw new Error('Invalid event')
  return show
}

export async function countAvailable(id: number, signal: AbortSignal) {
  const response = await fetch('/api/events/' + id + '/seats', { signal, cache: 'no-store' })
  if (!response.ok) throw new Error('Could not load seats')
  const seats = await response.json()
  if (!Array.isArray(seats) || !seats.every(s => typeof s?.available === 'boolean')) {
    throw new Error('Invalid seats')
  }
  return seats.filter(s => s.available).length
}
