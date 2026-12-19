import { useEffect, useState } from 'react'
import { Dialog } from './Dialog'
import { canSimulate, historyPage, HistoryError, simulate, type Booking, type HistoryPage, type Scenario } from './history'

const rupees = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' })
const money = (paise: number) => rupees.format(paise / 100)
const date = new Intl.DateTimeFormat('en-IN', { dateStyle: 'medium', timeStyle: 'short', timeZone: 'Asia/Kolkata' })
const when = (value: string) => date.format(new Date(value)) + ' IST'
const statuses: Record<string, string> = {
  DEMO_APPROVED: 'Demo approved', DEMO_DECLINED: 'Demo declined',
  NOT_REQUIRED: 'Free entry', UNPAID: 'Unpaid',
}

export function History({ close }: { close: () => void }) {
  const [request, setRequest] = useState({ page: 0 })
  const [data, setData] = useState<HistoryPage>()
  const [busy, setBusy] = useState<number>()
  const [error, setError] = useState('')

  useEffect(() => {
    const controller = new AbortController()
    const { signal } = controller
    historyPage(request.page, signal).then(result => {
      if (!signal.aborted) setData(result)
    }).catch(e => {
      if (!signal.aborted) setError(e instanceof HistoryError ? e.message : 'Could not load bookings.')
    })
    return () => controller.abort()
  }, [request])

  function go(page: number) {
    setData(undefined)
    setError('')
    setRequest({ page })
  }

  async function attempt(item: Booking, scenario: Scenario) {
    if (!data || busy) return
    setBusy(item.id)
    setError('')
    try {
      const paymentStatus = await simulate(item, scenario, data.demoPaymentsEnabled)
      setData({ ...data, items: data.items.map(row => row.id === item.id ? { ...row, paymentStatus } : row) })
    } catch (e) {
      setError(e instanceof HistoryError ? e.message : 'Payment result unavailable. Refresh your bookings.')
    } finally {
      setBusy(undefined)
    }
  }

  return <Dialog title="My bookings" close={close} busy={!!busy}>
    <section className="history">
      {error && <p role="alert">{error}</p>}
      {!data && !error && <p role="status">Loading bookings…</p>}
      {!data && error && <button onClick={() => go(request.page)}>Try again</button>}
      {data && <>
        <div className="history-bar"><span>{data.total} booking{data.total === 1 ? '' : 's'}</span>
          <button disabled={!!busy} onClick={() => go(data.page)}>Refresh</button>
        </div>
        {!data.items.length && <p>{data.page ? 'No more bookings.' : 'Your confirmed bookings will appear here.'}</p>}
        {data.items.map(item => <article key={item.id}>
          <div className="history-bar">
            <strong>#{item.id} · Seat {item.seatLabel}</strong>
            <span role="status" className="badge">{item.cancelledAt ? 'Cancelled' : statuses[item.paymentStatus] ?? 'Unknown'}</span>
          </div>
          <h3>{item.event.title}</h3>
          <p>{when(item.event.startsAt)}<br />{item.event.venueName}, {item.event.city}</p>
          <details>
            <summary>Receipt · {money(item.amountPaise)}</summary>
            <p>Booked {when(item.bookedAt)}</p>
            {item.cancelledAt && <p>Cancelled {when(item.cancelledAt)}</p>}
            <p>Seat {money(item.price.basePaise)} · Fee {money(item.price.feePaise)}</p>
          </details>
          {canSimulate(item, data.demoPaymentsEnabled) && <div className="simulation">
            <p>Demo only. No money moves.</p>
            <button className="primary" disabled={!!busy} onClick={() => attempt(item, 'APPROVE')}>
              {busy === item.id ? 'Updating…' : 'Simulate approval'}
            </button>
            <button disabled={!!busy} onClick={() => attempt(item, 'DECLINE')}>Simulate decline</button>
          </div>}
        </article>)}
        {(data.page > 0 || data.total > data.size) && <nav aria-label="Booking pages">
          <button disabled={!!busy || !data.page} onClick={() => go(data.page - 1)}>Previous</button>
          <span>Page {data.page + 1}</span>
          <button disabled={!!busy || (data.page + 1) * data.size >= data.total}
            onClick={() => go(data.page + 1)}>Next</button>
        </nav>}
      </>}
    </section>
  </Dialog>
}
