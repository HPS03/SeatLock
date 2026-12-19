import { StrictMode, useEffect, useState } from 'react'
import { createRoot } from 'react-dom/client'
import { Account } from './Account'
import { Dialog } from './Dialog'
import { countAvailable, loadDetails, loadEvents, type EventPage, type Show } from './events'
import './style.css'

const date = new Intl.DateTimeFormat('en-IN', {
  timeZone: 'Asia/Kolkata', weekday: 'short', day: 'numeric', month: 'short', year: 'numeric',
})
const time = new Intl.DateTimeFormat('en-IN', {
  timeZone: 'Asia/Kolkata', hour: 'numeric', minute: '2-digit', hour12: true,
})

function Details({ id, close }: { id: number; close: () => void }) {
  const [attempt, setAttempt] = useState(0)
  const [show, setShow] = useState<Show | null>(null)
  const [available, setAvailable] = useState<number | null>(null)
  const [failed, setFailed] = useState(false)
  useEffect(() => {
    const controller = new AbortController()
    const { signal } = controller
    loadDetails(id, signal).then(result => {
      if (!signal.aborted) setShow(result)
    }).catch(() => { if (!signal.aborted) setFailed(true) })
    countAvailable(id, signal).then(count => {
      if (!signal.aborted) setAvailable(count)
    }).catch(() => { if (!signal.aborted) setAvailable(-1) })
    return () => controller.abort()
  }, [id, attempt])
  const start = show && new Date(show.startsAt)
  return <Dialog title="Event details" close={close}>
    <div aria-live="polite">
      {show && start ? <>
        <h3 className="show-title">{show.title}</h3>
        <dl>
          <dt>When</dt><dd>{date.format(start)} · {time.format(start)} IST</dd>
          <dt>Venue</dt><dd>{show.venueName}, {show.city}</dd>
          <dt>Availability</dt><dd>{available === null ? 'Checking…' : available < 0
            ? 'Seat count unavailable' : available === 0 ? 'No seats available'
            : available + (available === 1 ? ' seat available' : ' seats available')}</dd>
        </dl>
      </> : <p>{failed ? 'Could not load this event.' : 'Loading event…'}</p>}
    </div>
    <button onClick={() => {
      setFailed(false)
      setShow(null)
      setAvailable(null)
      setAttempt(n => n + 1)
    }}>{failed ? 'Try again' : 'Refresh details'}</button>
  </Dialog>
}

function EventRow({ show, select }: { show: Show; select: () => void }) {
  const start = new Date(show.startsAt)
  return <li>
    <time dateTime={show.startsAt}>{date.format(start)}<span>{time.format(start)} IST</span></time>
    <div><h3>{show.title}</h3><span>{show.venueName} · {show.city}</span></div>
    <button onClick={select} aria-label={'View details for ' + show.title}>View details →</button>
  </li>
}

function App() {
  const [selected, setSelected] = useState<number | null>(null)
  const [request, setRequest] = useState({ page: 0 })
  const [data, setData] = useState<EventPage | null>(null)
  const [failed, setFailed] = useState(false)

  useEffect(() => {
    const controller = new AbortController()
    loadEvents(request.page, controller.signal)
      .then(result => { if (!controller.signal.aborted) setData(result) })
      .catch(() => { if (!controller.signal.aborted) setFailed(true) })
    return () => controller.abort()
  }, [request])

  function go(page: number) {
    setData(null)
    setFailed(false)
    setRequest({ page })
  }

  return <main>
    <header><b><i aria-hidden="true">S</i>SeatLock</b><Account /></header>
    {selected !== null && <Details id={selected} close={() => setSelected(null)} />}
    <section className="hero">
      <div><small>LIVE EVENTS</small><h1>Find your next<br />night out<span>.</span></h1></div>
      <div className="art" aria-hidden="true"><div className="ticket">ADMIT ONE<div /></div></div>
    </section>
    <section aria-labelledby="upcoming">
      <div className="heading"><h2 id="upcoming">Upcoming events</h2>
        {data && <button onClick={() => go(0)}>Refresh ↻</button>}
      </div>
      <div aria-live="polite">
        {failed ? <div className="notice">We couldn’t load events. <button onClick={() => go(request.page)}>Try again</button></div>
          : !data ? <p className="notice">Loading events…</p>
          : data.items.length ? <ul>{data.items.map(show => <EventRow key={show.id} show={show} select={() => setSelected(show.id)} />)}</ul>
          : <p className="notice">{data.page ? 'No more events on this page.' : 'No upcoming events yet. Check back soon.'}</p>}
      </div>
      {data && (data.page > 0 || data.total > data.size) && <nav aria-label="Event pages">
        <button disabled={!data.page} onClick={() => go(data.page - 1)}>← Previous</button>
        <span>Page {data.page + 1}</span>
        <button disabled={(data.page + 1) * data.size >= data.total} onClick={() => go(data.page + 1)}>Next →</button>
      </nav>}
    </section>
  </main>
}

createRoot(document.getElementById('root')!).render(<StrictMode><App /></StrictMode>)
