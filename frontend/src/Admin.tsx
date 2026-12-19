import { useEffect, useState, type FormEvent } from 'react'
import { Dialog } from './Dialog'
import { AdminError, createEvent, createSeat, createVenue, listVenues, type Venue } from './admin'
import { loadEvents, type EventPage, type Show } from './events'
import { loadSeats, type Seat } from './booking'

const tabs = ['Events', 'New venue', 'New event'] as const
type View = typeof tabs[number] | 'Seats'
const date = new Intl.DateTimeFormat('en-IN', { timeZone: 'Asia/Kolkata', dateStyle: 'medium', timeStyle: 'short' })
const money = new Intl.NumberFormat('en-IN', { currency: 'INR', style: 'currency' })

export function Admin({ close }: { close: () => void }) {
  const [view, setView] = useState<View>('Events')
  const [page, setPage] = useState(0)
  const [events, setEvents] = useState<EventPage>()
  const [venues, setVenues] = useState<Venue[]>([])
  const [venueId, setVenueId] = useState<number>()
  const [show, setShow] = useState<Show>()
  const [seats, setSeats] = useState<Seat[]>([])
  const [revision, reload] = useState(0)
  const [busy, setBusy] = useState(false)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  function change(next: View, message = '') {
    setNotice(message)
    setError('')
    setView(next)
    reload(n => n + 1)
  }

  useEffect(() => {
    const controller = new AbortController()
    const { signal } = controller
    async function load() {
      setLoading(true)
      setEvents(undefined)
      setVenues([])
      setSeats([])
      setError('')
      if (view === 'Events') {
        const data = await loadEvents(page, signal)
        if (!signal.aborted) setEvents(data)
      } else if (view === 'New event') {
        const data = await listVenues(signal)
        if (!signal.aborted) setVenues(data)
      } else if (view === 'Seats' && show) {
        const data = await loadSeats(show.id, signal)
        if (!signal.aborted) setSeats(data)
      }
    }
    load().catch(e => {
      if (!signal.aborted) setError(e instanceof AdminError ? e.message : 'Could not load the list.')
    }).finally(() => { if (!signal.aborted) setLoading(false) })
    return () => controller.abort()
  }, [page, view, show, revision])

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (busy) return
    const form = event.currentTarget
    const data = new FormData(form)
    const field = (name: string) => String(data.get(name) ?? '')
    setBusy(true)
    setNotice('')
    setError('')
    try {
      if (view === 'New venue') {
        const venue = await createVenue(field('name'), field('city'))
        setVenueId(venue.id)
        change('New event', 'Venue created. You can now publish an event.')
      } else if (view === 'New event') {
        const created = await createEvent(field('title'), Number(field('venue')), field('start'))
        setShow(created)
        setPage(0)
        change('Seats', 'Event published. Add seats below.')
      } else if (view === 'Seats' && show) {
        const seat = await createSeat(show.id, field('label'), field('price'))
        form.reset()
        change('Seats', 'Seat ' + seat.label + ' added.')
      }
    } catch (e) {
      setError(e instanceof AdminError ? e.message : 'Could not verify the change. Refresh before retrying.')
    } finally {
      setBusy(false)
    }
  }

  return <Dialog title="Admin dashboard" close={close} busy={busy}>
    <section className="admin">
      <div className="tabs">{tabs.map(tab => <button key={tab} disabled={busy}
        aria-pressed={tab === view} onClick={() => change(tab)}>{tab}</button>)}</div>
      {notice && <p role="status">{notice}</p>}
      {error && <p role="alert">{error} <button disabled={busy} onClick={() => change(view)}>Refresh</button></p>}
      {loading ? <p>Loading…</p> : <>
        {view === 'Events' && events && <>
          <h3>Upcoming events · {events.total}</h3>
          {!events.items.length && <p>No events on this page.</p>}
          {events.items.map(item => <article key={item.id}>
            <div><strong>{item.title}</strong><br />{item.venueName}, {item.city}<br />
              {date.format(new Date(item.startsAt))} IST</div>
            <button onClick={() => { setShow(item); change('Seats') }}>Manage seats</button>
          </article>)}
          {(page > 0 || events.total > events.size) && <nav aria-label="Admin events">
            <button disabled={!page} onClick={() => setPage(page - 1)}>Previous</button>
            Page {page + 1}
            <button disabled={(page + 1) * events.size >= events.total} onClick={() => setPage(page + 1)}>Next</button>
          </nav>}
        </>}
        {view === 'New venue' && <form key="venue" onSubmit={save}>
          <label>Venue name<input required name="name" maxLength={160} /></label>
          <label>City<input required name="city" maxLength={100} /></label>
          <button className="primary" disabled={busy}>Create venue</button>
        </form>}
        {view === 'New event' && (!venues.length ? <p>Create a venue first using New venue.</p> :
          <form key="event" onSubmit={save}>
            <label>Event title<input required name="title" maxLength={200} /></label>
            <label>Venue<select name="venue" required defaultValue={venueId ?? ''}>
              <option value="" disabled>Choose a venue</option>
              {venues.map(v => <option key={v.id} value={v.id}>{v.name}, {v.city} (#{v.id})</option>)}
            </select></label>
            <label>Start time (IST)<input name="start" type="datetime-local" required /></label>
            <button className="primary" disabled={busy}>Publish event</button>
          </form>)}
        {view === 'Seats' && show && <>
          <h3>{show.title}</h3>
          <p>{show.venueName}, {show.city} · {date.format(new Date(show.startsAt))} IST</p>
          <form key="seat" onSubmit={save}>
            <label>Seat label<input required name="label" placeholder="A1" maxLength={32} /></label>
            <label>Price (₹)<input required name="price" inputMode="decimal" placeholder="125.00" /></label>
            <button disabled={busy} className="primary">Add seat</button>
          </form>
          <h3>Seats · {seats.filter(s => s.available).length} of {seats.length} available</h3>
          {seats.map(s => <article key={s.id}><strong>{s.label}</strong>
            {money.format(s.pricePaise / 100)} · {s.available ? 'Available' : 'Unavailable'}</article>)}
        </>}
      </>}
    </section>
  </Dialog>
}
