import test from 'node:test'
import assert from 'node:assert/strict'
import { toPaise, startInIndia, createSeat, createVenue } from '../src/admin.ts'
import { currentUser } from '../src/auth.ts'

test('prices preserve paise and reject rounding, negatives and unsafe totals', () => {
  assert.equal(toPaise('0'), 0)
  assert.equal(toPaise('0.29'), 29)
  assert.equal(toPaise('125.9'), 12590)
  for (const value of ['-1', '2.999', '1e4', '', '99999999999999999']) assert.throws(() => toPaise(value))
})

test('event times use IST regardless of browser timezone', () => {
  assert.equal(startInIndia('2099-01-01T19:00'), '2099-01-01T13:30:00.000Z')
  assert.throws(() => startInIndia('2000-01-01T19:00'))
})

test('only an explicit admin flag shows administration', async t => {
  let admin = 'false'
  t.mock.method(globalThis, 'fetch', async () => Response.json({ email: 'guest@example.org', admin }))
  assert.equal((await currentUser()).admin, false)
  admin = true
  assert.equal((await currentUser()).admin, true)
})

test('admin seat writes send CSRF and exact paise, with clear conflict errors', async t => {
  t.mock.method(globalThis, 'fetch', async (url, options) => {
    if (url.endsWith('/csrf')) return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test' })
    assert.equal(options.headers.get('X-CSRF-TOKEN'), 'test')
    assert.equal(url, '/api/admin/events/4/seats')
    assert.deepEqual(JSON.parse(options.body), { label: 'B1', pricePaise: 15005 })
    return new Response(null, { status: 409 })
  })
  await assert.rejects(createSeat(4, ' B1 ', '150.05'), /already exists/)
})

test('denied venue creation does not report success', async t => {
  t.mock.method(globalThis, 'fetch', async url => url.endsWith('/csrf')
    ? Response.json({ headerName: 'X-CSRF-TOKEN', token: 'test' }) : new Response(null, { status: 403 }))
  await assert.rejects(createVenue('Town Hall', 'Gwalior'), /admin account/)
})
