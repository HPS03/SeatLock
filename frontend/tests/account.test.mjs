import test from 'node:test'
import assert from 'node:assert/strict'
import { authenticate, currentUser } from '../src/auth.ts'
import { loadDetails, countAvailable } from '../src/events.ts'

test('registration uses JSON, login uses form data, and each POST gets fresh CSRF', async t => {
  let count = 0
  const password = 'sample + & password'
  const email = 'guest@example.org'
  t.mock.method(globalThis, 'fetch', async (url, options) => {
    if (url === '/api/auth/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: String(++count) })
    assert.equal(options.method, 'POST')
    assert.equal(options.headers.get('X-CSRF-TOKEN'), String(count))
    if (url === '/api/auth/register') assert.deepEqual(JSON.parse(options.body), { email, password })
    if (url === '/api/auth/login') assert.deepEqual(Object.fromEntries(options.body), { email, password })
    if (url === '/api/auth/logout') assert.equal(options.body, undefined)
    return new Response(null, { status: 204 })
  })
  await authenticate({ type: 'register', email, password })
  await authenticate({ type: 'login', email, password })
  await authenticate({ type: 'logout' })
  assert.equal(count, 3)
})

test('a 401 on the session endpoint means signed out', async t => {
  t.mock.method(globalThis, 'fetch', async () => new Response(null, { status: 401 }))
  assert.equal(await currentUser(), null)
})

test('details reject a different event and availability excludes occupied seats', async t => {
  const signal = new AbortController().signal
  t.mock.method(globalThis, 'fetch', async url => Response.json(url.endsWith('/seats')
    ? [{ available: true }, { available: false }]
    : { id: 2, venueId: 3, title: 'Concert', city: 'Gwalior', venueName: 'Hall', startsAt: '2030-01-01T12:00:00Z' }))
  await assert.rejects(loadDetails(1, signal), /Invalid event/)
  assert.equal((await loadDetails(2, signal)).title, 'Concert')
  assert.equal(await countAvailable(2, signal), 1)
})
