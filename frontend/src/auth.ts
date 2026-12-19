export class AuthError extends Error {}

export type SessionUser = { email: string; admin: boolean }

export async function currentUser(signal?: AbortSignal): Promise<SessionUser | null> {
  const response = await fetch('/api/auth/me', { signal, cache: 'no-store' })
  if (response.status === 401) return null
  if (!response.ok) throw new AuthError('Could not check your session. Please retry.')
  const account = await response.json()
  if (!account || typeof account.email !== 'string') throw new AuthError('Invalid account response.')
  return { email: account.email, admin: account.admin === true }
}

type Action = { type: 'login' | 'register'; email: string; password: string } | { type: 'logout' }

export async function csrfHeaders() {
  // Spring rotates the token after login and logout.
  const csrf = await fetch('/api/auth/csrf', { cache: 'no-store' })
  if (!csrf.ok) throw new AuthError('Could not start a secure session. Please retry.')
  const { headerName, token } = await csrf.json()
  if (!headerName || !token) throw new AuthError('Missing session token. Please retry.')
  return new Headers({ [headerName]: token })
}

export async function authenticate(action: Action) {
  const headers = await csrfHeaders()
  let body: BodyInit | undefined
  if (action.type !== 'logout') {
    const credentials = { email: action.email.trim(), password: action.password }
    if (action.type === 'register') {
      headers.set('Content-Type', 'application/json')
      body = JSON.stringify(credentials)
    } else {
      body = new URLSearchParams(credentials)
    }
  }
  const response = await fetch('/api/auth/' + action.type, { method: 'POST', headers, body })
  if (response.status === 409) throw new AuthError('This email is already registered. Sign in instead.')
  if (response.status === 401) throw new AuthError('Check your email and password.')
  if (response.status === 403) throw new AuthError('Your session expired. Please try again.')
  if (response.status === 400) throw new AuthError('Check your email and password length.')
  if (!response.ok) throw new AuthError('The account service is unavailable. Please retry.')
}
