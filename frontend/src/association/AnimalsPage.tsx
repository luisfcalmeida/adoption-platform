import { useCallback, useEffect, useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import { api, ApiError } from '../api'
import type { Animal, Page } from '../types'
import { age, label } from '../format'
import { AnimalPhoto } from '../components/AnimalPhoto'
import { useFailure } from './useFailure'

const PAGE_SIZE = 20

/** The association's animals, with what can be done to each: edit, mark as adopted or available, delete. */
export function AnimalsPage() {
  const failure = useFailure()
  const location = useLocation()
  const navigate = useNavigate()
  const [page, setPage] = useState(0)
  const [animals, setAnimals] = useState<Page<Animal> | null>(null)
  const [error, setError] = useState<string | null>(null)
  // A message from the form ("Luna was added."), shown once.
  const [message, setMessage] = useState<string | null>(() => {
    const flash = (location.state as { flash?: unknown } | null)?.flash
    return typeof flash === 'string' ? flash : null
  })

  useEffect(() => {
    if (message) {
      navigate(location.pathname, { replace: true, state: null })
    }
    // Only on the first render: the message is now in this page's state.
  }, [])

  const load = useCallback(async () => {
    try {
      setAnimals(await api.myAnimals(page, PAGE_SIZE))
      setError(null)
    } catch (e) {
      setError(failure(e))
    }
  }, [page, failure])

  useEffect(() => {
    void load()
  }, [load])

  return (
    <div className="wrap area">
      <div className="area-head">
        <div>
          <h1 className="area-title">Your animals</h1>
          {animals && <p className="area-lead">{animals.totalElements === 1 ? '1 animal' : `${animals.totalElements} animals`}</p>}
        </div>
        <Link to="/association/animals/new" className="button">Add an animal</Link>
      </div>
      {message && <p className="notice notice-ok" role="status">{message}</p>}
      {error && <p className="status status-error" role="alert">{error}</p>}
      {!animals && !error && <p className="status" role="status">Loading your animals…</p>}
      {animals && animals.totalElements === 0 && (
        <div className="panel empty-panel">
          <h2>No animals yet</h2>
          <p className="panel-lead">Add the first one: it appears on the public list right away, ready for applications.</p>
          <Link to="/association/animals/new" className="button">Add an animal</Link>
        </div>
      )}
      {animals && animals.content.length > 0 && (
        <ul className="manage-list">
          {animals.content.map((animal) => (
            <AnimalRow key={animal.id} animal={animal} onChanged={(text) => { setMessage(text); void load() }} />
          ))}
        </ul>
      )}
      {animals && animals.totalPages > 1 && (
        <nav className="pager" aria-label="Pages">
          <button type="button" className="button button-ghost button-small" disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</button>
          <span>Page {page + 1} of {animals.totalPages}</span>
          <button type="button" className="button button-ghost button-small" disabled={page + 1 >= animals.totalPages}
                  onClick={() => setPage(page + 1)}>Next</button>
        </nav>
      )}
    </div>
  )
}

type Confirming = 'adopted' | 'delete' | null

function AnimalRow({ animal, onChanged }: { animal: Animal; onChanged: (message: string) => void }) {
  const failure = useFailure()
  const [confirming, setConfirming] = useState<Confirming>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const adopted = animal.adoptionStatus === 'ADOPTED'
  const details = [label(animal.species), label(animal.sex), animal.size ? label(animal.size) : null, age(animal.birthDate)]
    .filter(Boolean).join(' · ')

  async function run(action: () => Promise<unknown>, done: string) {
    setBusy(true)
    setError(null)
    try {
      await action()
      setConfirming(null)
      onChanged(done)
    } catch (e) {
      if (e instanceof ApiError && e.status === 409) {
        setError(adopted
          ? `${animal.name} has adoption applications, so it can't be deleted. It stays listed as adopted.`
          : `${animal.name} has adoption applications, so it can't be deleted. Mark it as adopted instead.`)
      } else {
        setError(failure(e))
      }
    } finally {
      setBusy(false)
    }
  }

  return (
    <li className="manage-item">
      <AnimalPhoto animal={animal} className="manage-photo" />
      <div className="manage-info">
        <p className="manage-name">
          <Link to={`/animals/${animal.id}`}>{animal.name}</Link>
          <span className={`status-pill static ${adopted ? 'is-adopted' : 'is-available'}`}>{label(animal.adoptionStatus)}</span>
        </p>
        <p className="manage-meta">{details}</p>
      </div>
      <div className="manage-actions">
        <Link to={`/association/animals/${animal.id}`} className="button button-ghost button-small">Edit</Link>
        {adopted
          ? <button type="button" className="button button-ghost button-small" disabled={busy}
                    onClick={() => run(() => api.setAdoptionStatus(animal.id, 'AVAILABLE'), `${animal.name} is available again.`)}>
              Mark available
            </button>
          : <button type="button" className="button button-ghost button-small" onClick={() => setConfirming('adopted')}>Mark adopted</button>}
        <button type="button" className="button button-ghost button-small button-danger" onClick={() => setConfirming('delete')}>Delete</button>
      </div>
      {confirming && (
        <div className="confirm" role="group" aria-label={confirming === 'delete' ? `Delete ${animal.name}` : `Mark ${animal.name} as adopted`}>
          <p>
            {confirming === 'delete'
              ? `Delete ${animal.name}? This can't be undone.`
              : `Mark ${animal.name} as adopted? Its pending applications are rejected.`}
          </p>
          <div className="confirm-actions">
            <button type="button" className={`button button-small ${confirming === 'delete' ? 'button-danger-solid' : ''}`} disabled={busy}
                    onClick={() => confirming === 'delete'
                      ? run(() => api.deleteAnimal(animal.id), `${animal.name} was deleted.`)
                      : run(() => api.setAdoptionStatus(animal.id, 'ADOPTED'), `${animal.name} is marked as adopted.`)}>
              {confirming === 'delete' ? 'Delete' : 'Mark adopted'}
            </button>
            <button type="button" className="button button-ghost button-small" onClick={() => { setConfirming(null); setError(null) }}>Cancel</button>
          </div>
        </div>
      )}
      {error && <p className="status status-error manage-error" role="alert">{error}</p>}
    </li>
  )
}
