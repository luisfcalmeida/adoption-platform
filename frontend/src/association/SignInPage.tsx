import { useState, type FormEvent, type ReactNode } from 'react'
import { Link, Navigate, useLocation } from 'react-router'
import { api, ApiError } from '../api'
import type { Account, NextStep, TotpSetup } from '../types'
import { useAccount } from './AccountContext'
import { CodeField, EmailField, PasswordField, passwordFieldErrors, problem } from './fields'
import { QrCode } from './QrCode'
import { CheckIcon, LockIcon } from '../components/Icons'

const MIN_PASSWORD = 15
const MAX_PASSWORD = 64

const STEPS: ReadonlyArray<[NextStep | 'PASSWORD', string]> = [
  ['PASSWORD', 'Password'], ['CHANGE_PASSWORD', 'New password'], ['SET_UP_TOTP', 'Authenticator'], ['ENTER_TOTP_CODE', 'Code'],
]

/**
 * Logging in, one step at a time, as the API's `nextStep` says: password, then (first time) a new password and
 * adding the account to an authenticator app, then the app's code.
 */
export function SignInPage() {
  const { state, setAccount, refresh, logOut } = useAccount()
  const location = useLocation()
  const from = (location.state as { from?: unknown } | null)?.from
  const next = typeof from === 'string' && from.startsWith('/association') ? from : '/association'
  // The initial password, kept in memory only between the first two steps so it isn't asked twice.
  const [initialPassword, setInitialPassword] = useState<string | null>(null)
  // Whether this login included choosing a new password, so the step stays in the list once done.
  const [newPasswordStep, setNewPasswordStep] = useState(false)

  const account = state.status === 'signed-in' ? state.account : null
  const step: NextStep | 'PASSWORD' = account ? account.nextStep : 'PASSWORD'
  if (step === 'NONE') {
    return <Navigate to={next} replace />
  }

  const advance = async () => {
    await refresh()
  }

  return (
    <div className="wrap auth">
      <section className="panel auth-panel" aria-labelledby="auth-title">
        <ol className="auth-steps" aria-label="Steps">
          {STEPS.filter(([key]) => key !== 'CHANGE_PASSWORD' || step === 'CHANGE_PASSWORD' || newPasswordStep)
            .map(([key, name], index, shown) => {
              const position = shown.findIndex(([k]) => k === step)
              const status = index < position ? 'done' : index === position ? 'current' : 'todo'
              return (
                <li key={key} className={`auth-step is-${status}`} aria-current={status === 'current' ? 'step' : undefined}>
                  <span>{status === 'done' ? <CheckIcon /> : index + 1}</span>{name}
                </li>
              )
            })}
        </ol>
        {state.status === 'signed-out' && state.reason === 'expired' && step === 'PASSWORD' && (
          <p className="notice" role="status">Your session ended. Log in again to continue.</p>
        )}
        {state.status === 'signed-out' && state.reason === 'logged-out' && step === 'PASSWORD' && (
          <p className="notice notice-ok" role="status">You're logged out. This browser no longer keeps anything from your session.</p>
        )}
        {step === 'PASSWORD' && <PasswordStep onDone={(result, password) => {
          setInitialPassword(result.nextStep === 'CHANGE_PASSWORD' ? password : null)
          setNewPasswordStep(result.nextStep === 'CHANGE_PASSWORD')
          setAccount(result)
        }} />}
        {step === 'CHANGE_PASSWORD' && account && (
          <NewPasswordStep account={account} initialPassword={initialPassword}
                           onDone={async () => { setInitialPassword(null); await advance() }} />
        )}
        {step === 'SET_UP_TOTP' && <TotpSetupStep onDone={advance} />}
        {step === 'ENTER_TOTP_CODE' && account && <CodeStep account={account} onDone={advance} />}
        {account && (
          <p className="auth-switch">
            Not {account.name}? <button type="button" className="link-button" onClick={() => void logOut()}>Log out</button>
          </p>
        )}
      </section>
      <aside className="auth-aside" aria-label="About this area">
        <h2>For rescue <em className="serif">associations</em></h2>
        <p>List your animals, read applications and choose the right home for each of them.</p>
        <ul>
          <li><LockIcon /><span>Two-step login: your password and a code from an authenticator app on your phone.</span></li>
          <li><LockIcon /><span>No account? Accounts are created by the platform's operator for verified associations.</span></li>
        </ul>
        <Link to="/" className="back">← Back to the animals</Link>
      </aside>
    </div>
  )
}

function StepHeading({ title, children }: { title: string; children: ReactNode }) {
  return (
    <>
      <h1 id="auth-title">{title}</h1>
      <p className="panel-lead">{children}</p>
    </>
  )
}

function PasswordStep({ onDone }: { onDone: (account: Account, password: string) => void }) {
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setError(null)
    try {
      onDone(await api.login(email.trim(), password), password)
    } catch (e) {
      setError(e instanceof ApiError && e.status === 401 ? 'Wrong email or password.' : problem(e))
      setBusy(false)
    }
  }

  return (
    <form onSubmit={submit}>
      <StepHeading title="Log in">Welcome back. Use the email and password of your association's account.</StepHeading>
      <EmailField label="Email" value={email} onChange={setEmail} autoFocus />
      <PasswordField label="Password" value={password} onChange={setPassword} autoComplete="current-password" maxLength={128} />
      {error && <p className="status status-error" role="alert">{error}</p>}
      <button type="submit" className="send" disabled={busy}>{busy ? 'Logging in…' : 'Continue'}</button>
    </form>
  )
}

function NewPasswordStep({ account, initialPassword, onDone }: { account: Account; initialPassword: string | null; onDone: () => Promise<void> }) {
  const [current, setCurrent] = useState(initialPassword ?? '')
  const [password, setPassword] = useState('')
  const [repeat, setRepeat] = useState('')
  const [errors, setErrors] = useState<{ current?: string; password?: string; repeat?: string; form?: string }>({})
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (password !== repeat) {
      setErrors({ repeat: "The two passwords don't match." })
      return
    }
    setBusy(true)
    setErrors({})
    try {
      await api.changePassword(current, password)
      await onDone()
    } catch (e) {
      const fields = e instanceof ApiError ? e.fieldErrors : {}
      const fieldErrors = passwordFieldErrors(fields)
      // A field's own message says what's wrong; the general one only when no field has one.
      setErrors({ ...fieldErrors, form: fieldErrors.current || fieldErrors.password ? undefined : problem(e, 'The password could not be changed.') })
      setBusy(false)
    }
  }

  return (
    <form onSubmit={submit}>
      <StepHeading title="Choose your password">
        {account.name}, you logged in with the password the operator gave you. Choose your own to continue.
      </StepHeading>
      {initialPassword === null && (
        <PasswordField label="Password from the operator" value={current} onChange={setCurrent} autoComplete="current-password"
                       maxLength={128} error={errors.current} autoFocus />
      )}
      <PasswordField label="New password" value={password} onChange={setPassword} autoComplete="new-password"
                     minLength={MIN_PASSWORD} maxLength={MAX_PASSWORD} error={errors.password} autoFocus={initialPassword !== null}
                     hint={`${MIN_PASSWORD} to ${MAX_PASSWORD} characters. A few unrelated words make a strong one; a password manager is even better.`} />
      <PasswordField label="Repeat the new password" value={repeat} onChange={setRepeat} autoComplete="new-password"
                     maxLength={MAX_PASSWORD} error={errors.repeat} />
      {errors.form && <p className="status status-error" role="alert">{errors.form}</p>}
      <button type="submit" className="send" disabled={busy}>{busy ? 'Saving…' : 'Save and continue'}</button>
    </form>
  )
}

function TotpSetupStep({ onDone }: { onDone: () => Promise<void> }) {
  const [setup, setSetup] = useState<TotpSetup | null>(null)
  const [code, setCode] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [copied, setCopied] = useState(false)

  async function start() {
    setBusy(true)
    setError(null)
    try {
      setSetup(await api.startTotpSetup())
    } catch (e) {
      if (e instanceof ApiError && e.status === 409) {
        await onDone() // Already set up (in another tab): the next step is the code.
        return
      }
      setError(problem(e))
    } finally {
      setBusy(false)
    }
  }

  async function confirm(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setError(null)
    try {
      await api.confirmTotpSetup(code)
      await onDone()
    } catch (e) {
      setError(e instanceof ApiError && e.status === 400 ? "That code didn't work. Wait for the next one in the app and try again." : problem(e))
      setCode('')
      setBusy(false)
    }
  }

  if (!setup) {
    return (
      <div>
        <StepHeading title="Add your phone">
          Every login asks for a code from an authenticator app, so a stolen password alone can't open your account.
          Install one first if you don't have it: Google Authenticator, Microsoft Authenticator, Duo Mobile, Aegis or 1Password all work.
        </StepHeading>
        {error && <p className="status status-error" role="alert">{error}</p>}
        <button type="button" className="send" onClick={start} disabled={busy}>{busy ? 'Preparing…' : "I have an app, let's start"}</button>
      </div>
    )
  }

  const key = setup.secret.match(/.{1,4}/g)?.join(' ') ?? setup.secret
  return (
    <form onSubmit={confirm}>
      <StepHeading title="Scan this code">
        In the app, add an account and scan the code. It's shown only now: don't take a screenshot of it.
      </StepHeading>
      <div className="totp-setup">
        <QrCode value={setup.otpauthUri} label="QR code to add the account to an authenticator app" />
        <div className="totp-key">
          <p>Can't scan? Type this key in the app instead (time-based, 6 digits):</p>
          <code>{key}</code>
          <button type="button" className="button button-ghost button-small" onClick={() => {
            void navigator.clipboard?.writeText(setup.secret).then(() => setCopied(true))
          }}>{copied ? 'Copied' : 'Copy key'}</button>
        </div>
      </div>
      <CodeField value={code} onChange={setCode} error={error ?? undefined} autoFocus />
      <button type="submit" className="send" disabled={busy || code.length !== 6}>{busy ? 'Checking…' : 'Confirm and continue'}</button>
    </form>
  )
}

function CodeStep({ account, onDone }: { account: Account; onDone: () => Promise<void> }) {
  const [code, setCode] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setError(null)
    try {
      await api.enterCode(code)
      await onDone()
    } catch (e) {
      setError(e instanceof ApiError && e.status === 400 ? "That code didn't work. Wait for the next one in the app and try again." : problem(e))
      setCode('')
      setBusy(false)
    }
  }

  return (
    <form onSubmit={submit}>
      <StepHeading title="Enter your code">Hi {account.name}. Open your authenticator app and type the code it shows now.</StepHeading>
      <CodeField value={code} onChange={setCode} error={error ?? undefined} autoFocus />
      <button type="submit" className="send" disabled={busy || code.length !== 6}>{busy ? 'Checking…' : 'Log in'}</button>
    </form>
  )
}
