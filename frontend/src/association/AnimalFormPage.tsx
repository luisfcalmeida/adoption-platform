import { useEffect, useId, useState, type FormEvent, type ReactNode } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { api, ApiError } from '../api'
import type { Animal, AnimalInput, Sex, Size, Species } from '../types'
import { label } from '../format'
import { useSignedInAccount } from './AccountContext'
import { useFailure } from './useFailure'

const SPECIES: readonly Species[] = ['DOG', 'CAT', 'OTHER']
const SEXES: readonly Sex[] = ['FEMALE', 'MALE']
const SIZES: readonly Size[] = ['SMALL', 'MEDIUM', 'LARGE', 'GIANT']
const MAX_NAME = 50
const MAX_DESCRIPTION = 2000

interface Values {
  name: string
  species: Species | ''
  sex: Sex | ''
  size: Size | ''
  birthDate: string
  description: string
}

const EMPTY: Values = { name: '', species: '', sex: '', size: '', birthDate: '', description: '' }

/** Today in the browser's time zone, as YYYY-MM-DD (the latest birth date allowed). */
function today(): string {
  const now = new Date()
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
}

/** Adding an animal (/association/animals/new) or editing one (/association/animals/{id}). */
export function AnimalFormPage() {
  const { id } = useParams()
  const account = useSignedInAccount()
  const failure = useFailure()
  const navigate = useNavigate()
  const editing = id !== 'new'
  const animalId = editing && /^\d{1,18}$/.test(id ?? '') ? Number(id) : null
  const [original, setOriginal] = useState<Animal | null>(null)
  const [values, setValues] = useState<Values>(EMPTY)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [fieldErrors, setFieldErrors] = useState<Partial<Record<keyof Values, string>>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    if (!editing) {
      return
    }
    if (animalId === null) {
      setLoadError('There is no such animal.')
      return
    }
    let current = true
    api.animal(animalId).then((animal) => {
      if (!current) return
      if (animal.association.id !== account.id) {
        setLoadError('This animal belongs to another association.')
        return
      }
      setOriginal(animal)
      setValues({
        name: animal.name, species: animal.species, sex: animal.sex, size: animal.size ?? '',
        birthDate: animal.birthDate ?? '', description: animal.description ?? '',
      })
    }).catch((e: unknown) => {
      if (current) setLoadError(e instanceof ApiError && e.status === 404 ? 'There is no such animal.' : failure(e))
    })
    return () => {
      current = false
    }
  }, [editing, animalId, account.id, failure])

  const set = <K extends keyof Values>(key: K) => (value: Values[K]) => setValues((previous) => ({ ...previous, [key]: value }))

  async function submit(event: FormEvent) {
    event.preventDefault()
    const missing: Partial<Record<keyof Values, string>> = {}
    if (!values.species) missing.species = 'Choose one.'
    if (!values.sex) missing.sex = 'Choose one.'
    if (Object.keys(missing).length > 0) {
      setFieldErrors(missing)
      return
    }
    const input: AnimalInput = {
      name: values.name.trim(),
      description: values.description.trim() || null,
      // There's no photo field yet: an animal's photo is sent back as it was, since PUT clears what's left out.
      photoUrl: original?.photoUrl ?? null,
      species: values.species as Species,
      sex: values.sex as Sex,
      size: values.size || null,
      birthDate: values.birthDate || null,
    }
    setBusy(true)
    setFieldErrors({})
    setFormError(null)
    try {
      const saved = original ? await api.updateAnimal(original.id, input) : await api.createAnimal(input)
      navigate('/association/animals', { state: { flash: original ? `${saved.name} was saved.` : `${saved.name} was added.` } })
    } catch (e) {
      const fields = e instanceof ApiError ? e.fieldErrors : {}
      const known: Partial<Record<keyof Values, string>> = {}
      for (const key of ['name', 'species', 'sex', 'size', 'birthDate', 'description'] as const) {
        if (Object.hasOwn(fields, key)) {
          known[key] = sentence(fields[key] ?? '')
        }
      }
      setFieldErrors(known)
      setFormError(Object.keys(known).length > 0 ? null : failure(e, 'The animal could not be saved.'))
      setBusy(false)
    }
  }

  if (loadError) {
    return (
      <div className="wrap area">
        <h1 className="area-title">Edit animal</h1>
        <p className="status status-error" role="alert">{loadError}</p>
        <Link to="/association/animals" className="back">← Your animals</Link>
      </div>
    )
  }
  if (editing && !original) {
    return <div className="wrap area"><p className="status" role="status">Loading…</p></div>
  }

  return (
    <div className="wrap area">
      <Link to="/association/animals" className="back">← Your animals</Link>
      <h1 className="area-title">{original ? `Edit ${original.name}` : 'Add an animal'}</h1>
      <form className="panel animal-form" onSubmit={submit}>
        <TextInput label="Name" value={values.name} onChange={set('name')} error={fieldErrors.name} maxLength={MAX_NAME} required />
        <Choice legend="Species" name="species" options={SPECIES} value={values.species} onChange={set('species')} error={fieldErrors.species} />
        <Choice legend="Sex" name="sex" options={SEXES} value={values.sex} onChange={set('sex')} error={fieldErrors.sex} />
        <div className="form-row">
          <Field label="Size" optional error={fieldErrors.size}>
            {(id, describedBy) => (
              <select id={id} value={values.size} onChange={(event) => set('size')(event.target.value as Size | '')} aria-describedby={describedBy}>
                <option value="">Not given</option>
                {SIZES.map((size) => <option key={size} value={size}>{label(size)}</option>)}
              </select>
            )}
          </Field>
          <Field label="Birth date" optional error={fieldErrors.birthDate} hint="An estimate is fine.">
            {(id, describedBy) => (
              <input id={id} type="date" value={values.birthDate} max={today()} min="1990-01-01"
                     onChange={(event) => set('birthDate')(event.target.value)} aria-describedby={describedBy} />
            )}
          </Field>
        </div>
        <Field label="Description" optional error={fieldErrors.description}
               hint={`${values.description.length} / ${MAX_DESCRIPTION}. Temperament, health, what kind of home suits it.`}>
          {(id, describedBy) => (
            <textarea id={id} value={values.description} rows={6} maxLength={MAX_DESCRIPTION}
                      onChange={(event) => set('description')(event.target.value)} aria-describedby={describedBy} />
          )}
        </Field>
        {formError && <p className="status status-error" role="alert">{formError}</p>}
        <div className="form-actions">
          <button type="submit" className="button" disabled={busy}>{busy ? 'Saving…' : original ? 'Save changes' : 'Add animal'}</button>
          <Link to="/association/animals" className="button button-ghost">Cancel</Link>
        </div>
      </form>
    </div>
  )
}

function sentence(text: string): string {
  return `${text.charAt(0).toUpperCase()}${text.slice(1)}${/[.!?]$/.test(text) ? '' : '.'}`
}

function TextInput({ label: name, value, onChange, error, maxLength, required }: {
  label: string; value: string; onChange: (value: string) => void; error?: string; maxLength: number; required?: boolean
}) {
  const id = useId()
  return (
    <div className={`field ${error ? 'has-error' : ''}`}>
      <input id={id} value={value} placeholder=" " maxLength={maxLength} required={required}
             onChange={(event) => onChange(event.target.value)} aria-invalid={error ? true : undefined}
             aria-describedby={error ? `${id}-error` : undefined} />
      <label htmlFor={id}>{name}</label>
      {error && <p id={`${id}-error`} className="field-error">{error}</p>}
    </div>
  )
}

/** A labelled control with a label above it (for selects, dates and long text). */
function Field({ label: name, optional, error, hint, children }: {
  label: string; optional?: boolean; error?: string; hint?: string; children: (id: string, describedBy: string | undefined) => ReactNode
}) {
  const id = useId()
  const describedBy = error ? `${id}-error` : hint ? `${id}-hint` : undefined
  return (
    <div className={`field-stacked ${error ? 'has-error' : ''}`}>
      <label htmlFor={id}>{name}{optional && <span className="optional"> optional</span>}</label>
      {children(id, describedBy)}
      {error && <p id={`${id}-error`} className="field-error">{error}</p>}
      {!error && hint && <p id={`${id}-hint`} className="hint">{hint}</p>}
    </div>
  )
}

/** One choice out of a few, as radio buttons drawn like pills. */
function Choice<T extends string>({ legend, name, options, value, onChange, error }: {
  legend: string; name: string; options: readonly T[]; value: T | ''; onChange: (value: T) => void; error?: string
}) {
  const id = useId()
  return (
    <fieldset className={`choice ${error ? 'has-error' : ''}`} aria-describedby={error ? `${id}-error` : undefined}>
      <legend>{legend}</legend>
      <div className="choice-options">
        {options.map((option) => (
          <label key={option} className="choice-option">
            <input type="radio" name={name} value={option} checked={value === option} onChange={() => onChange(option)} />
            <span>{label(option)}</span>
          </label>
        ))}
      </div>
      {error && <p id={`${id}-error`} className="field-error">{error}</p>}
    </fieldset>
  )
}
