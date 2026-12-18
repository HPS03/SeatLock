import test from 'node:test'
import assert from 'node:assert/strict'
import { loadEvents } from '../src/events.ts'

test('requests the correct page and forwards cancellation', async t => {
  const page = { items: [], page: 2, total: 16, size: 8 }
  const signal = new AbortController().signal
  t.mock.method(globalThis, 'fetch', async (url, init) => {
    assert.equal(url, '/api/events?page=2&size=8')
    assert.equal(init.signal, signal)
    return Response.json(page)
  })
  assert.deepEqual(await loadEvents(2, signal), page)
})

test('rejects an invalid event before formatting its date', async t => {
  t.mock.method(globalThis, 'fetch', async () => Response.json({
    items: [{ id: 1, title: 'Show', venueId: 2, venueName: 'Hall', city: 'Gwalior', startsAt: 'bad' }],
    page: 0, total: 1, size: 8,
  }))
  await assert.rejects(loadEvents(0, new AbortController().signal), /Invalid event/)
})

test('rejects API failures', async t => {
  t.mock.method(globalThis, 'fetch', async () => new Response(null, { status: 503 }))
  await assert.rejects(loadEvents(0, new AbortController().signal), /503/)
})
