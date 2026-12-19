import test from 'node:test'
import assert from 'node:assert/strict'
import { confirmSeat, loadSeats, quote, reserve, secondsLeft } from '../src/booking.ts'

const signal = new AbortController().signal
const price = { basePaise: 12500, feePaise: 500, totalPaise: 13000 }
const csrf = () => Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test' })

test('deadline uses absolute time, rounds up and stops at zero', () => {
  const deadline = new Date(300000).toISOString()
  assert.equal(secondsLeft(deadline, 0), 300)
  assert.equal(secondsLeft(deadline, 299999), 1)
  assert.equal(secondsLeft(deadline, 300000), 0)
  assert.equal(secondsLeft(deadline, 400000), 0)
})

test('expired hold cannot start confirmation', async t => {
  const fetch = t.mock.method(globalThis, 'fetch', () => assert.fail('unexpected request'))
  await assert.rejects(confirmSeat({ seatId: 7, expiresAt: new Date(0).toISOString() }, price), /expired/)
  assert.equal(fetch.mock.callCount(), 0)
})

test('hold and confirmation send CSRF and the exact server total', async t => {
  const expiresAt = new Date(Date.now() + 60000).toISOString()
  t.mock.method(globalThis, 'fetch', async (url, options) => {
    if (url.endsWith('/csrf')) return csrf()
    assert.equal(options.headers.get('X-CSRF-TOKEN'), 'test')
    if (url.endsWith('/holds')) {
      assert.deepEqual(JSON.parse(options.body), { seatId: 7 })
      return Response.json({ seatId: 7, expiresAt })
    }
    assert.equal(url, '/api/bookings/confirm')
    assert.deepEqual(JSON.parse(options.body), { seatId: 7, expectedTotalPaise: 13000 })
    return Response.json({ seatId: 7, id: 1, amountPaise: 13000, paymentStatus: 'UNPAID' })
  })
  const receipt = await confirmSeat(await reserve(7), price)
  assert.equal(receipt.paymentStatus, 'UNPAID')
})

test('invalid totals and ambiguous availability are rejected', async t => {
  t.mock.method(globalThis, 'fetch', async url => Response.json(url.endsWith('/seats')
    ? [{ id: 7, label: 'A1', pricePaise: 12500, available: 'false' }]
    : { ...price, totalPaise: 0 }))
  await assert.rejects(quote(7, signal), /Invalid price/)
  await assert.rejects(loadSeats(1, signal), /Seat data/)
})

test('competing customer gets an availability message', async t => {
  t.mock.method(globalThis, 'fetch', async url => url.endsWith('/csrf') ? csrf() : new Response(null, { status: 409 }))
  await assert.rejects(reserve(7), /no longer available/)
})
