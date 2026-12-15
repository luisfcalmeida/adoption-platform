import { useState, type FormEvent } from 'react'
import { api, ApiError } from '../api'
import type { Animal, NewApplication } from '../types'
import { ArrowIcon, CheckIcon, LockIcon } from './Icons'

// The same limits as the API (CreateApplicationRequest), so most mistakes are caught before sending.
const MAX_NAME = 100
const MAX_EMAIL = 254
const MAX_PHONE = 20
const MAX_MESSAGE = 2000
const PHONE_PATTERN = '\\+?[0-9]( ?[0-9]){5,}'

type Field = 'applicantName' | 'applicantEmail' | 'applicantPhone' | 'message'

export function ApplicationForm({ animal }: { animal: Animal }) {
  const [values, setValues] = useState<Record<Field, string>>({ applicantName: '', applicantEmail: '', applicantPhone: '', message: '' })
  const [fieldErrors, setFieldErrors] = useState<Partial<Record<Field, string>>>({})
  const [error, setError] = useState<string | null>(null)
  const [sending, setSending] = useState(false)
  const [sent, setSent] = useState(false)

  const update = (field: Field) => (event: { target: { value: string } }) =>
    setValues((previous) => ({ ...previous, [field]: event.target.value }))

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setSending(true)
    setError(null)
    setFieldErrors({})
    const application: NewApplication = {
      applicantName: values.applicantName.trim(),
      applicantEmail: values.applicantEmail.trim(),
      ...(values.applicantPhone.trim() && { applicantPhone: values.applicantPhone.trim() }),
      ...(values.message.trim() && { message: values.message.trim() }),
    }
    try {
      await api.apply(animal.id, application)
      setSent(true)
    } catch (e) {
      setError(messageFor(e))
      if (e instanceof ApiError) {
        setFieldErrors(pickFieldErrors(e.fieldErrors))
      }
    } finally {
      setSending(false)
    }
  }

  if (sent) {
    return (
      <section className="panel sent" aria-live="polite">
        <span className="sent-check"><CheckIcon /></span>
        <h2>Application sent</h2>
        <p className="panel-lead">Thank you! {animal.association.name} has your application to adopt {animal.name}. Here's what happens next.</p>
        <ol className="timeline">
          <li><b>1</b><p>The association reads your application<small>Usually within a few days</small></p></li>
          <li><b>2</b><p>They contact you to arrange a visit<small>By email or phone</small></p></li>
          <li><b>3</b><p>You meet {animal.name}<small>And decide together</small></p></li>
        </ol>
      </section>
    )
  }

  const progress = [values.applicantName.trim(), values.applicantEmail.trim(), values.applicantPhone.trim() || values.message.trim()]
    .filter(Boolean).length

  return (
    <section className="panel application" aria-labelledby="apply-title">
      <h2 id="apply-title">Apply to adopt {animal.name}</h2>
      <p className="panel-lead">It takes about two minutes. {animal.association.name} will get back to you.</p>
      <div className="progress" aria-hidden="true">
        {[0, 1, 2].map((step) => <i key={step} className={step < progress ? 'done' : ''} />)}
      </div>
      <form onSubmit={submit}>
        <TextField id="applicantName" label="Your name" value={values.applicantName} onChange={update('applicantName')}
                   error={fieldErrors.applicantName} required maxLength={MAX_NAME} autoComplete="name" />
        <TextField id="applicantEmail" label="Email" type="email" value={values.applicantEmail} onChange={update('applicantEmail')}
                   error={fieldErrors.applicantEmail} required maxLength={MAX_EMAIL} autoComplete="email" />
        <TextField id="applicantPhone" label="Phone" optional type="tel" value={values.applicantPhone} onChange={update('applicantPhone')}
                   error={fieldErrors.applicantPhone} maxLength={MAX_PHONE} autoComplete="tel" pattern={PHONE_PATTERN}
                   hint="Digits and single spaces, optionally starting with +" />
        <div className={`field ${fieldErrors.message ? 'has-error' : ''}`}>
          <textarea id="message" value={values.message} onChange={update('message')} maxLength={MAX_MESSAGE} rows={4}
                    placeholder=" " aria-invalid={fieldErrors.message ? true : undefined}
                    aria-describedby={fieldErrors.message ? 'message-error' : 'message-hint'} />
          <label htmlFor="message">About you and your home <span className="optional">optional</span></label>
          {fieldErrors.message
            ? <p id="message-error" className="field-error">{fieldErrors.message}</p>
            : <p id="message-hint" className="hint">A few words help the association get to know you.</p>}
        </div>
        {error && <p className="status status-error" role="alert">{error}</p>}
        <button type="submit" className="send" disabled={sending}>
          {sending ? 'Sending…' : <>Send application <ArrowIcon /></>}
        </button>
      </form>
      <p className="privacy">
        <LockIcon />
        <span>Only {animal.association.name} sees your details, and only to contact you about {animal.name}. Nothing is stored in your browser.</span>
      </p>
    </section>
  )
}

interface TextFieldProps {
  id: Field
  label: string
  optional?: boolean
  value: string
  onChange: (event: { target: { value: string } }) => void
  error?: string
  hint?: string
  type?: 'text' | 'email' | 'tel'
  required?: boolean
  maxLength: number
  autoComplete: string
  pattern?: string
}

function TextField({ id, label, optional, value, onChange, error, hint, type = 'text', required, maxLength, autoComplete, pattern }: TextFieldProps) {
  const describedBy = error ? `${id}-error` : hint ? `${id}-hint` : undefined
  return (
    <div className={`field ${error ? 'has-error' : ''}`}>
      <input id={id} name={id} type={type} value={value} onChange={onChange} required={required} maxLength={maxLength}
             autoComplete={autoComplete} pattern={pattern} placeholder=" " aria-invalid={error ? true : undefined}
             aria-describedby={describedBy} />
      <label htmlFor={id}>{label}{optional && <span className="optional"> optional</span>}</label>
      {error && <p id={`${id}-error`} className="field-error">{error}</p>}
      {!error && hint && <p id={`${id}-hint`} className="hint">{hint}</p>}
    </div>
  )
}

const FIELDS: readonly Field[] = ['applicantName', 'applicantEmail', 'applicantPhone', 'message']

/** Only the form's own fields, from an object that came over the network. */
function pickFieldErrors(errors: Record<string, string>): Partial<Record<Field, string>> {
  const picked: Partial<Record<Field, string>> = {}
  for (const field of FIELDS) {
    if (Object.hasOwn(errors, field)) {
      picked[field] = errors[field]
    }
  }
  return picked
}

function messageFor(e: unknown): string {
  if (!(e instanceof ApiError)) {
    return 'Something went wrong. Please try again.'
  }
  switch (e.status) {
    case 400:
      return 'Please check the highlighted fields.'
    case 409:
      return e.message
    case 429:
      return `Too many applications from this connection. Please try again${e.retryAfterSeconds ? ` in ${Math.ceil(e.retryAfterSeconds / 60)} minute(s)` : ' later'}.`
    default:
      return e.status === 0 ? e.message : 'The application could not be sent. Please try again later.'
  }
}
