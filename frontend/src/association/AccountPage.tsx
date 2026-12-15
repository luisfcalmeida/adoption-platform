import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router'
import { api, ApiError } from '../api'
import type { Session } from '../types'
import { useAccount, useSignedInAccount } from './AccountContext'
import { PasswordField, passwordFieldErrors, problem } from './fields'
import { describeBrowser, formatDateTime, timeAgo } from './sessions'
import { SIGN_IN } from './AssociationArea'

const MIN_PASSWORD = 15
const MAX_PASSWORD = 64

export function AccountPage() {
  const account = useSignedInAccount()
  const { logOut } = useAccount()
  const navigate = useNavigate()

  return (
    <div className="wrap area">
      <h1 className="area-title">Your account</h1>
      <p className="area-lead">{account.name} · {account.email}</p>
      <div className="account-grid">
        <ChangePassword />
        <Sessions />
        <section className="panel" aria-labelledby="logout-title">
          <h2 id="logout-title">Log out</h2>
          <p className="panel-lead">Ends this session and clears what this browser kept from it. Always log out on a shared computer.</p>
          <button type="button" className="button" onClick={async () => {
            await logOut()
            navigate(SIGN_IN, { replace: true })
          }}>Log out</button>
        </section>
      </div>
    </div>
  )
}

function ChangePassword() {
  const { sessionEnded } = useAccount()
  const [current, setCurrent] = useState('')
  const [password, setPassword] = useState('')
  const [repeat, setRepeat] = useState('')
  const [errors, setErrors] = useState<{ current?: string; password?: string; repeat?: string; form?: string }>({})
  const [busy, setBusy] = useState(false)
  const [done, setDone] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault()
    setDone(false)
    if (password !== repeat) {
      setErrors({ repeat: "The two passwords don't match." })
      return
    }
    setBusy(true)
    setErrors({})
    try {
      await api.changePassword(current, password)
      setCurrent('')
      setPassword('')
      setRepeat('')
      setDone(true)
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) {
        sessionEnded()
        return
      }
      const fields = e instanceof ApiError ? e.fieldErrors : {}
      const fieldErrors = passwordFieldErrors(fields)
      // A field's own message says what's wrong; the general one only when no field has one.
      setErrors({ ...fieldErrors, form: fieldErrors.current || fieldErrors.password ? undefined : problem(e, 'The password could not be changed.') })
    } finally {
      setBusy(false)
    }
  }

  return (
    <section className="panel" aria-labelledby="password-title">
      <h2 id="password-title">Change password</h2>
      <p className="panel-lead">Every other place you're logged in is logged out when the password changes.</p>
      <form onSubmit={submit}>
        <PasswordField label="Current password" value={current} onChange={setCurrent} autoComplete="current-password"
                       maxLength={128} error={errors.current} />
        <PasswordField label="New password" value={password} onChange={setPassword} autoComplete="new-password"
                       minLength={MIN_PASSWORD} maxLength={MAX_PASSWORD} error={errors.password}
                       hint={`${MIN_PASSWORD} to ${MAX_PASSWORD} characters.`} />
        <PasswordField label="Repeat the new password" value={repeat} onChange={setRepeat} autoComplete="new-password"
                       maxLength={MAX_PASSWORD} error={errors.repeat} />
        {errors.form && <p className="status status-error" role="alert">{errors.form}</p>}
        {done && <p className="notice notice-ok" role="status">Password changed. Your other sessions were logged out.</p>}
        <button type="submit" className="button" disabled={busy}>{busy ? 'Saving…' : 'Change password'}</button>
      </form>
    </section>
  )
}

/** Where the account is logged in. Ending a session asks for the password again. */
function Sessions() {
  const { sessionEnded } = useAccount()
  const [sessions, setSessions] = useState<Session[] | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [ending, setEnding] = useState<string | 'others' | null>(null)
  const [message, setMessage] = useState<string | null>(null)

  const load = useCallback(async () => {
    try {
      setSessions(await api.sessions())
      setError(null)
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) {
        sessionEnded()
      } else {
        setError(problem(e))
      }
    }
  }, [sessionEnded])

  useEffect(() => {
    void load()
  }, [load])

  const others = sessions?.filter((session) => !session.current).length ?? 0

  return (
    <section className="panel sessions-panel" aria-labelledby="sessions-title">
      <h2 id="sessions-title">Where you're logged in</h2>
      <p className="panel-lead">Don't recognise one? End it, then change your password.</p>
      {error && <p className="status status-error" role="alert">{error}</p>}
      {message && <p className="notice notice-ok" role="status">{message}</p>}
      {!sessions && !error && <p className="status" role="status">Loading sessions…</p>}
      {sessions && (
        <ul className="sessions">
          {sessions.map((session) => (
            <li key={session.id} className={session.current ? 'is-current' : ''}>
              <div className="session-info">
                <p className="session-device">
                  {describeBrowser(session.userAgent) ?? 'Unknown browser'}
                  {session.current && <span className="status-pill static is-available">This browser</span>}
                </p>
                <p className="session-meta">
                  {session.clientIp ?? 'Unknown address'} · logged in {formatDateTime(session.loggedInAt) ?? '–'}
                  {' '}· last used {timeAgo(session.lastActiveAt) ?? '–'}
                </p>
              </div>
              {!session.current && ending !== session.id && (
                <button type="button" className="button button-ghost button-small" onClick={() => setEnding(session.id)}>End</button>
              )}
              {ending === session.id && (
                <ConfirmWithPassword label="End this session" onCancel={() => setEnding(null)} onConfirm={async (password) => {
                  await api.endSession(session.id, password)
                  setEnding(null)
                  setMessage('Session ended.')
                  await load()
                }} />
              )}
            </li>
          ))}
        </ul>
      )}
      {others > 0 && ending !== 'others' && (
        <button type="button" className="button button-ghost" onClick={() => setEnding('others')}>End all other sessions</button>
      )}
      {ending === 'others' && (
        <ConfirmWithPassword label="End all other sessions" onCancel={() => setEnding(null)} onConfirm={async (password) => {
          const ended = await api.endOtherSessions(password)
          setEnding(null)
          setMessage(`${ended} session${ended === 1 ? '' : 's'} ended.`)
          await load()
        }} />
      )}
    </section>
  )
}

function ConfirmWithPassword({ label, onConfirm, onCancel }: { label: string; onConfirm: (password: string) => Promise<void>; onCancel: () => void }) {
  const { sessionEnded } = useAccount()
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setError(null)
    try {
      await onConfirm(password)
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) {
        sessionEnded()
        return
      }
      setError(e instanceof ApiError && e.status === 400 ? 'Wrong password.' : problem(e))
      setBusy(false)
    }
  }

  return (
    <form className="confirm" onSubmit={submit}>
      <PasswordField label="Your password" value={password} onChange={setPassword} autoComplete="current-password"
                     maxLength={128} error={error ?? undefined} autoFocus />
      <div className="confirm-actions">
        <button type="submit" className="button button-small" disabled={busy}>{busy ? 'Ending…' : label}</button>
        <button type="button" className="button button-ghost button-small" onClick={onCancel}>Cancel</button>
      </div>
    </form>
  )
}
