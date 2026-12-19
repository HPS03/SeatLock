import test from 'node:test'
import assert from 'node:assert/strict'
import { canSimulate, historyPage, simulate } from '../src/history.ts'

const booking = {
  id: 12, seatId: 7, seatLabel: 'A1', amountPaise: 13000, paymentStatus: 'UNPAID',
  bookedAt: '2026-12-19T10:00:00Z', cancelledAt: null,
  event: { title: 'Concert', city: 'Gwalior', venueName: 'Town Hall', startsAt: '2030-01-01T12:00:00Z' },
  price: { basePaise: 12500, feePaise: 500, totalPaise: 13000 },
}

test('history requests the signed-in user’s page without caching', async t => {
  t.mock.method(globalThis, 'fetch', async (url, options) => {
    assert.equal(url, '/api/bookings?page=1&size=5')
    assert.equal(options.cache, 'no-store')
    return Response.json({ page: 1, size: 5, total: 6, items: [booking], demoPaymentsEnabled: false })
  })
  const page = await historyPage(1, new AbortController().signal)
  assert.deepEqual(page.items, [booking])
  assert.equal(canSimulate(booking, page.demoPaymentsEnabled), false)
})

test('only active unpaid or declined bookings allow simulation', () => {
  assert.ok(canSimulate(booking, true))
  assert.ok(canSimulate({ ...booking, paymentStatus: 'DEMO_DECLINED' }, true))
  assert.ok(!canSimulate({ ...booking, paymentStatus: 'DEMO_APPROVED' }, true))
  assert.ok(!canSimulate({ ...booking, amountPaise: 0 }, true))
  assert.ok(!canSimulate({ ...booking, cancelledAt: booking.bookedAt }, true))
})

test('simulation sends CSRF and the receipt total, and rejects another receipt', async t => {
  let bookingId = 12
  t.mock.method(globalThis, 'fetch', async (url, options) => {
    if (url.endsWith('/csrf')) return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test' })
    assert.equal(url, '/api/bookings/12/demo-payment')
    assert.equal(options.headers.get('X-CSRF-TOKEN'), 'test')
    assert.deepEqual(JSON.parse(options.body), { scenario: 'APPROVE', expectedAmountPaise: 13000 })
    return Response.json({ bookingId, amountPaise: 13000, status: 'DEMO_APPROVED' })
  })
  assert.equal(await simulate(booking, 'APPROVE', true), 'DEMO_APPROVED')
  bookingId++
  await assert.rejects(simulate(booking, 'APPROVE', true), /verify/)
})

test('expired sessions prompt a new login', async t => {
  t.mock.method(globalThis, 'fetch', async () => new Response(null, { status: 401 }))
  await assert.rejects(historyPage(0, new AbortController().signal), /Sign in/)
})
