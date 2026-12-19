import { Admin } from './Admin'
import { History } from './History'
import { forgetHolds } from './Checkout'
import { useEffect, useState, type FormEvent } from 'react'
import { authenticate, AuthError, currentUser, type SessionUser } from './auth'
import { Dialog } from './Dialog'

export function Account({ refresh }: { refresh: () => void }) {
  const [user, setUser] = useState<SessionUser | null>(null)
  const [adminOpen, setAdminOpen] = useState(false)
  const [open, setOpen] = useState(false)
  const [historyOpen, setHistoryOpen] = useState(false)
  const [register, setRegister] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [email, setEmail] = useState('')
  const [session, setSession] = useState<'checking' | 'ready' | 'failed'>('checking')

  useEffect(() => {
    if (session !== 'checking') return
    const controller = new AbortController()
    currentUser(controller.signal).then(value => {
      if (!controller.signal.aborted) {
        setUser(value)
        setSession('ready')
      }
    }).catch(() => { if (!controller.signal.aborted) setSession('failed') })
    return () => controller.abort()
  }, [session])

  function switchMode(next: boolean) {
    setError('')
    setNotice('')
    setRegister(next)
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = event.currentTarget
    const password = String(new FormData(form).get('password') ?? '')
    setBusy(true)
    setError('')
    setNotice('')
    try {
      if (user) {
        await authenticate({ type: 'logout' })
        setUser(null)
      } else if (register) {
        await authenticate({ type: 'register', email, password })
        setRegister(false)
        setNotice('Account created. Sign in to continue.')
        return
      } else {
        await authenticate({ type: 'login', email, password })
        const account = await currentUser()
        if (!account) throw new AuthError('Could not verify your session. Please sign in again.')
        setUser(account)
      }
      forgetHolds()
      setEmail('')
      setOpen(false)
    } catch (cause) {
      setError(cause instanceof AuthError ? cause.message : 'Connection failed. Please retry.')
    } finally {
      setBusy(false)
    }
  }

  if (session !== 'ready') return <button disabled={session === 'checking'}
    onClick={() => setSession('checking')}>{session === 'checking' ? 'Checking…' : 'Retry account'}</button>

  const title = user ? 'My account' : register ? 'Create account' : 'Sign in'
  return <>
    {user?.admin && <button aria-label="Admin" onClick={() => setAdminOpen(true)}>Admin</button>}
    {user?.admin && adminOpen && <Admin close={() => { setAdminOpen(false); refresh() }} />}
    {user && <button onClick={() => setHistoryOpen(true)}>My bookings</button>}
    {user && historyOpen && <History close={() => setHistoryOpen(false)} />}
    <button className="primary" onClick={() => { switchMode(false); setOpen(true) }}>
      {user ? 'My account' : 'Sign in'}
    </button>
    {open && <Dialog title={title} close={() => setOpen(false)} busy={busy}>
      <form onSubmit={submit}>
        {notice && <p role="status">{notice}</p>}
        {user ? <p>{user.email}</p> : <>
          <label>Email address<input type="email" required autoComplete="email" maxLength={254}
            value={email} onChange={e => setEmail(e.target.value)} /></label>
          <label>Password<input key={title} type="password" name="password" required
            minLength={register ? 12 : undefined} maxLength={128}
            autoComplete={register ? 'new-password' : 'current-password'} /></label>
          {register && <span>Use 12–128 characters.</span>}
        </>}
        {error && <p role="alert">{error}</p>}
        <button className="primary" disabled={busy}>{busy ? 'Please wait…' : user ? 'Sign out' : title}</button>
        {!user && <button type="button" disabled={busy} onClick={() => switchMode(!register)}>
          {register ? 'Already registered? Sign in' : 'Create account'}
        </button>}
      </form>
    </Dialog>}
  </>
}
