import { useId, useState, type ChangeEvent } from 'react'

interface FieldProps {
  label: string
  value: string
  onChange: (value: string) => void
  error?: string
  hint?: string
  autoComplete: string
  maxLength: number
  minLength?: number
  required?: boolean
  autoFocus?: boolean
}

/**
 * A password field: type=password, pasting and password managers allowed (ASVS V6.2.6, V6.2.7), and a button
 * to show what was typed. The value is never trimmed (V6.2.8).
 */
export function PasswordField({ label, value, onChange, error, hint, autoComplete, maxLength, minLength, required = true, autoFocus }: FieldProps) {
  const id = useId()
  const [visible, setVisible] = useState(false)
  const describedBy = error ? `${id}-error` : hint ? `${id}-hint` : undefined
  return (
    <div className={`field field-password ${error ? 'has-error' : ''}`}>
      <input id={id} type={visible ? 'text' : 'password'} value={value} placeholder=" " autoComplete={autoComplete}
             onChange={(event: ChangeEvent<HTMLInputElement>) => onChange(event.target.value)} maxLength={maxLength}
             minLength={minLength} required={required} autoFocus={autoFocus} spellCheck={false} autoCapitalize="none"
             aria-invalid={error ? true : undefined} aria-describedby={describedBy} />
      <label htmlFor={id}>{label}</label>
      <button type="button" className="reveal" aria-label={visible ? 'Hide password' : 'Show password'} aria-controls={id}
              onClick={() => setVisible((shown) => !shown)}>
        {visible ? 'Hide' : 'Show'}
      </button>
      {error && <p id={`${id}-error`} className="field-error">{error}</p>}
      {!error && hint && <p id={`${id}-hint`} className="hint">{hint}</p>}
    </div>
  )
}

export function EmailField({ label, value, onChange, error, autoFocus }: Pick<FieldProps, 'label' | 'value' | 'onChange' | 'error' | 'autoFocus'>) {
  const id = useId()
  return (
    <div className={`field ${error ? 'has-error' : ''}`}>
      <input id={id} type="email" value={value} placeholder=" " autoComplete="username" required maxLength={254}
             onChange={(event) => onChange(event.target.value)} autoFocus={autoFocus} spellCheck={false}
             autoCapitalize="none" aria-invalid={error ? true : undefined} aria-describedby={error ? `${id}-error` : undefined} />
      <label htmlFor={id}>{label}</label>
      {error && <p id={`${id}-error`} className="field-error">{error}</p>}
    </div>
  )
}

/** The 6-digit code from the authenticator app; the phone's keyboard shows digits and can fill it in. */
export function CodeField({ value, onChange, error, autoFocus }: Pick<FieldProps, 'value' | 'onChange' | 'error' | 'autoFocus'>) {
  const id = useId()
  return (
    <div className={`field field-code ${error ? 'has-error' : ''}`}>
      <input id={id} type="text" inputMode="numeric" autoComplete="one-time-code" pattern="[0-9]{6}" maxLength={6}
             required value={value} placeholder=" " autoFocus={autoFocus}
             onChange={(event) => onChange(event.target.value.replace(/\D/g, '').slice(0, 6))}
             aria-invalid={error ? true : undefined} aria-describedby={error ? `${id}-error` : `${id}-hint`} />
      <label htmlFor={id}>6-digit code</label>
      {error
        ? <p id={`${id}-error`} className="field-error">{error}</p>
        : <p id={`${id}-hint`} className="hint">From your authenticator app. Each code works once.</p>}
    </div>
  )
}

/** A friendly message for an API error; "too many attempts" says when to try again. */
export function problem(e: unknown, fallback = 'Something went wrong. Try again.'): string {
  if (typeof e !== 'object' || e === null || !('status' in e)) {
    return fallback
  }
  const error = e as { status: number; message: string; retryAfterSeconds: number | null }
  if (error.status === 429) {
    const minutes = error.retryAfterSeconds ? Math.ceil(error.retryAfterSeconds / 60) : null
    return `Too many attempts. Try again ${minutes ? `in ${minutes} minute${minutes === 1 ? '' : 's'}` : 'later'}.`
  }
  if (error.status === 0) {
    return error.message
  }
  return error.message || fallback
}

/**
 * The API's field messages for a password change ("is incorrect", "must not contain 'rescue'") as sentences
 * under the fields.
 */
export function passwordFieldErrors(fields: Record<string, string>): { current?: string; password?: string } {
  const sentence = (text: string) => `${text.charAt(0).toUpperCase()}${text.slice(1)}${/[.!?]$/.test(text) ? '' : '.'}`
  return {
    current: Object.hasOwn(fields, 'currentPassword') ? 'Wrong password.' : undefined,
    password: Object.hasOwn(fields, 'newPassword') ? sentence(fields.newPassword ?? '') : undefined,
  }
}
