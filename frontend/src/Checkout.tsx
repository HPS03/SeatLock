import { useEffect, useState } from 'react'
import { BookingError, confirmSeat, loadSeats, quote, reserve, secondsLeft,
  type Hold, type Price, type Receipt, type Seat } from './booking'

const currency = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' })
const money = (paise: number) => currency.format(paise / 100)
type Reservation = Hold & { label: string }
const active = new Map<number, Reservation>()
export function forgetHolds() { active.clear() }

export function Checkout({ eventId, busy, setBusy }: {
  eventId: number; busy: boolean; setBusy: (value: boolean) => void
}) {
  const [hold, setHold] = useState(() => active.get(eventId))
  const [seats, setSeats] = useState<Seat[]>()
  const [chosen, setChosen] = useState<Seat>()
  const [price, setPrice] = useState<Price>()
  const [receipt, setReceipt] = useState<Receipt>()
  const [error, setError] = useState('')
  const [revision, refresh] = useState(0)
  const [left, setLeft] = useState(() => hold ? secondsLeft(hold.expiresAt) : 0)

  useEffect(() => {
    if (!hold || receipt) return
    const tick = () => {
      const remaining = secondsLeft(hold.expiresAt)
      setLeft(remaining)
      if (!remaining) {
        active.delete(eventId)
        clearInterval(timer)
      }
    }
    const timer = setInterval(tick, 500)
    tick()
    return () => clearInterval(timer)
  }, [hold, receipt, eventId])

  useEffect(() => {
    const controller = new AbortController()
    const { signal } = controller
    setError('')
    setPrice(undefined)
    setSeats(undefined)
    setChosen(undefined)
    async function load() {
      if (hold) {
        const result = await quote(hold.seatId, signal)
        if (!signal.aborted) setPrice(result)
      } else {
        const result = await loadSeats(eventId, signal)
        if (!signal.aborted) setSeats(result)
      }
    }
    load().catch(e => {
      if (!signal.aborted) setError(e instanceof BookingError ? e.message : 'Could not load data. Please retry.')
    })
    return () => controller.abort()
  }, [hold, eventId, revision])

  async function submit() {
    if (busy) return
    setBusy(true)
    setError('')
    try {
      if (hold && price) {
        const result = await confirmSeat(hold, price)
        active.delete(eventId)
        setReceipt(result)
      } else if (chosen) {
        const next = { ...await reserve(chosen.id), label: chosen.label }
        active.set(eventId, next)
        setLeft(secondsLeft(next.expiresAt))
        setHold(next)
      }
    } catch (e) {
      setError(e instanceof BookingError ? e.message : 'Could not verify the result. Retry the same request.')
    } finally {
      setBusy(false)
    }
  }

  if (receipt) return <section className="summary" role="status">
    <h3>Booking confirmed</h3>
    <p>Booking #{receipt.id} · Seat {hold?.label}</p>
    <strong>{money(receipt.amountPaise)}</strong>
    <p>Payment status: {receipt.paymentStatus.replaceAll('_', ' ').toLowerCase()}</p>
  </section>

  if (hold && !left && !busy) return <section className="summary">
    <p role="alert">Your hold expired. Select an available seat to try again.</p>
    <button onClick={() => setHold(undefined)}>Reload seats</button>
  </section>

  const count = seats?.filter(seat => seat.available).length
  return <section className="checkout">
    {hold ? <>
      <div className="summary">
        <strong>Seat {hold.label}</strong>
        <span role="timer" aria-label="Hold remaining">{Math.floor(left / 60)}:{String(left % 60).padStart(2, '0')} left</span>
        {price ? <>
          <p>Seat price <b>{money(price.basePaise)}</b></p>
          <p>Booking fee <b>{money(price.feePaise)}</b></p>
          <p className="total">Total <b>{money(price.totalPaise)}</b></p>
        </> : !error && <p>Checking price…</p>}
      </div>
      <p>Confirmation reserves your seat. No payment is taken.</p>
      <button className="primary" disabled={busy || !price || !left} onClick={submit}>
        {busy ? 'Confirming…' : 'Confirm booking'}
      </button>
    </> : <>
      {seats ? <>
        <strong>{count === 0 ? 'No seats available' : count + (count === 1 ? ' seat available' : ' seats available')}</strong>
        <div className="seats" role="group" aria-label="Choose one seat">
          {seats.map(seat => <button key={seat.id} disabled={busy || !seat.available}
            aria-pressed={chosen?.id === seat.id} onClick={() => setChosen(seat)}>
            {seat.label}<span>{seat.available ? money(seat.pricePaise) : 'Taken'}</span>
          </button>)}
        </div>
        {!!count && <button className="primary" disabled={busy || !chosen} onClick={submit}>
          {busy ? 'Reserving…' : chosen ? 'Hold seat ' + chosen.label : 'Choose a seat'}
        </button>}
      </> : !error && <p>Loading seats…</p>}
    </>}
    {error && <p role="alert">{error}</p>}
    <button disabled={busy} onClick={() => refresh(n => n + 1)}>{hold ? 'Refresh quote' : 'Refresh seats'}</button>
  </section>
}
