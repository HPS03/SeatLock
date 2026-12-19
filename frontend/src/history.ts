import { csrfHeaders } from './auth.ts'
import type { Price, Receipt } from './booking'
import type { Show } from './events'

export type Booking = Receipt & {
  event: Show
  seatLabel: string
  bookedAt: string
  cancelledAt: string | null
  price: Price
}
export type HistoryPage = {
  items: Booking[]; total: number; page: number; size: number; demoPaymentsEnabled: boolean
}
export type Scenario = 'APPROVE' | 'DECLINE'

export class HistoryError extends Error {}

export function canSimulate(item: Booking, enabled: boolean) {
  return enabled === true && item.cancelledAt === null && item.amountPaise > 0
    && ['UNPAID', 'DEMO_DECLINED'].includes(item.paymentStatus)
}

const validAmount = (value: unknown) => Number.isSafeInteger(value) && Number(value) >= 0

function validBooking(item: Booking) {
  return Number.isSafeInteger(item?.id) && item.id > 0 && typeof item.seatLabel === 'string'
    && typeof item.paymentStatus === 'string' && Number.isFinite(Date.parse(item.bookedAt))
    && (item.cancelledAt === null || Number.isFinite(Date.parse(item.cancelledAt)))
    && typeof item.event?.title === 'string' && Number.isFinite(Date.parse(item.event.startsAt))
    && typeof item.event.city === 'string' && typeof item.event.venueName === 'string'
    && validAmount(item.amountPaise) && validAmount(item.price?.basePaise) && validAmount(item.price.feePaise)
    && item.amountPaise === item.price.totalPaise && item.amountPaise === item.price.basePaise + item.price.feePaise
}

export async function historyPage(page: number, signal: AbortSignal): Promise<HistoryPage> {
  const response = await fetch('/api/bookings?page=' + page + '&size=5', { signal, cache: 'no-store' })
  if (response.status === 401) throw new HistoryError('Your session expired. Sign in again.')
  if (!response.ok) throw new HistoryError('Could not load your bookings.')
  const data = await response.json()
  if (data?.page !== page || data.size !== 5 || !validAmount(data.total)
    || !Array.isArray(data.items) || !data.items.every(validBooking)) {
    throw new HistoryError('Could not read the booking details.')
  }
  return data
}

export async function simulate(item: Booking, scenario: Scenario, enabled: boolean) {
  if (!canSimulate(item, enabled)) throw new HistoryError('Demo payment unavailable.')
  const headers = await csrfHeaders()
  headers.set('Content-Type', 'application/json')
  const response = await fetch('/api/bookings/' + item.id + '/demo-payment', {
    method: 'POST', headers,
    body: JSON.stringify({ scenario, expectedAmountPaise: item.amountPaise }),
  })
  if (response.status === 401 || response.status === 403) throw new HistoryError('Sign in again to continue.')
  if (!response.ok) throw new HistoryError('Could not update this payment. Refresh your bookings.')
  const result = await response.json()
  if (result?.bookingId !== item.id || result.amountPaise !== item.amountPaise
    || !['DEMO_APPROVED', 'DEMO_DECLINED'].includes(result.status)) {
    throw new HistoryError('Could not verify this payment. Refresh your bookings.')
  }
  return result.status as string
}
