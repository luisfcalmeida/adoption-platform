import { useCallback, useEffect, useMemo, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { api, ApiError } from '../api'
import type { Animal, Application, ApplicationStatus, Page } from '../types'
import { useFailure } from './useFailure'
import { formatDateTime } from './sessions'

const PAGE_SIZE = 20
const TABS: ReadonlyArray<[ApplicationStatus | null, string]> = [
  ['PENDING', 'Waiting'], ['APPROVED', 'Approved'], ['REJECTED', 'Rejected'], [null, 'All'],
]

function statusFrom(value: string | null): ApplicationStatus | null {
  if (value === 'all') return null
  return value === 'APPROVED' || value === 'REJECTED' ? value : 'PENDING'
}

/** Applications for the association's animals, waiting ones first; each can be approved or rejected. */
export function ApplicationsPage() {
  const failure = useFailure()
  const [params, setParams] = useSearchParams()
  const status = statusFrom(params.get('status'))
  const page = Math.max(0, Number.parseInt(params.get('page') ?? '0', 10) || 0)
  const [applications, setApplications] = useState<Page<Application> | null>(null)
  const [animals, setAnimals] = useState<Map<number, Animal>>(new Map())
  const [error, setError] = useState<string | null>(null)
  const [message, setMessage] = useState<string | null>(null)

  const load = useCallback(async () => {
    try {
      const [list, mine] = await Promise.all([api.myApplications(status, page, PAGE_SIZE), api.allMyAnimals()])
      setApplications(list)
      setAnimals(new Map(mine.map((animal) => [animal.id, animal])))
      setError(null)
    } catch (e) {
      setError(failure(e))
    }
  }, [status, page, failure])

  useEffect(() => {
    void load()
  }, [load])

  const pendingByAnimal = useMemo(() => {
    const counts = new Map<number, number>()
    for (const application of applications?.content ?? []) {
      if (application.status === 'PENDING') {
        counts.set(application.animalId, (counts.get(application.animalId) ?? 0) + 1)
      }
    }
    return counts
  }, [applications])

  const show = (next: ApplicationStatus | null, nextPage = 0) => {
    setMessage(null)
    setApplications(null)
    setParams({ ...(next === 'PENDING' ? {} : { status: next ?? 'all' }), ...(nextPage > 0 ? { page: String(nextPage) } : {}) })
  }

  return (
    <div className="wrap area">
      <h1 className="area-title">Applications</h1>
      <p className="area-lead">Contact the applicant before deciding. Approving marks the animal as adopted and rejects its other waiting applications.</p>
      <div className="segmented tabs" role="group" aria-label="Show">
        {TABS.map(([value, name]) => (
          <button key={name} type="button" aria-pressed={status === value} onClick={() => show(value)}>{name}</button>
        ))}
      </div>
      {message && <p className="notice notice-ok" role="status">{message}</p>}
      {error && <p className="status status-error" role="alert">{error}</p>}
      {!applications && !error && <p className="status" role="status">Loading applications…</p>}
      {applications && applications.totalElements === 0 && (
        <div className="panel empty-panel">
          <h2>{status === 'PENDING' ? 'Nothing waiting' : 'No applications here'}</h2>
          <p className="panel-lead">New applications for your animals appear here as soon as they're sent.</p>
        </div>
      )}
      {applications && applications.content.length > 0 && (
        <ul className="applications">
          {applications.content.map((application) => (
            <ApplicationCard key={application.id} application={application} animal={animals.get(application.animalId)}
                             otherPending={applications.totalPages > 1 ? null : (pendingByAnimal.get(application.animalId) ?? 1) - 1}
                             onChanged={(text) => { setMessage(text); void load() }} />
          ))}
        </ul>
      )}
      {applications && applications.totalPages > 1 && (
        <nav className="pager" aria-label="Pages">
          <button type="button" className="button button-ghost button-small" disabled={page === 0} onClick={() => show(status, page - 1)}>Previous</button>
          <span>Page {page + 1} of {applications.totalPages}</span>
          <button type="button" className="button button-ghost button-small" disabled={page + 1 >= applications.totalPages}
                  onClick={() => show(status, page + 1)}>Next</button>
        </nav>
      )}
    </div>
  )
}

const STATUS_NAMES: Record<ApplicationStatus, string> = { PENDING: 'Waiting', APPROVED: 'Approved', REJECTED: 'Rejected' }

function ApplicationCard({ application, animal, otherPending, onChanged }: {
  application: Application; animal: Animal | undefined
  /** Other waiting applications for the same animal; null when the list has more pages and can't tell. */
  otherPending: number | null
  onChanged: (message: string) => void
}) {
  const failure = useFailure()
  const [confirming, setConfirming] = useState<'approve' | 'reject' | null>(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const animalName = animal?.name ?? `Animal #${application.animalId}`
  const phone = application.applicantPhone

  async function decide(approve: boolean) {
    setBusy(true)
    setError(null)
    try {
      await (approve ? api.approve(application.id) : api.reject(application.id))
      onChanged(approve
        ? `Approved: ${animalName} goes to ${application.applicantName}, and is now marked as adopted.`
        : `${application.applicantName}'s application for ${animalName} was rejected.`)
    } catch (e) {
      if (e instanceof ApiError && e.status === 409) {
        onChanged('That application had already been decided (or its animal adopted), so the list was refreshed.')
        return
      }
      setError(failure(e))
      setBusy(false)
    }
  }

  return (
    <li className={`application-card is-${application.status.toLowerCase()}`}>
      <div className="application-head">
        <div>
          <h2 className="application-name">{application.applicantName}</h2>
          <p className="manage-meta">
            For <Link to={`/animals/${application.animalId}`}>{animalName}</Link> · sent {formatDateTime(application.createdAt) ?? '–'}
            {application.reviewedAt && <> · decided {formatDateTime(application.reviewedAt) ?? '–'}</>}
          </p>
        </div>
        <span className={`status-pill static is-${application.status.toLowerCase()}`}>{STATUS_NAMES[application.status]}</span>
      </div>
      <dl className="contact">
        <div><dt>Email</dt><dd><a href={`mailto:${application.applicantEmail}`}>{application.applicantEmail}</a></dd></div>
        {phone && <div><dt>Phone</dt><dd><a href={`tel:${phone.replace(/\s/g, '')}`}>{phone}</a></dd></div>}
      </dl>
      {application.message
        ? <p className="application-message">{application.message}</p>
        : <p className="manage-meta">No message.</p>}
      {application.status === 'PENDING' && !confirming && (
        <div className="confirm-actions">
          <button type="button" className="button button-small" onClick={() => setConfirming('approve')}>Approve</button>
          <button type="button" className="button button-ghost button-small" onClick={() => setConfirming('reject')}>Reject</button>
        </div>
      )}
      {confirming && (
        <div className="confirm" role="group" aria-label={confirming === 'approve' ? 'Confirm approval' : 'Confirm rejection'}>
          <p>
            {confirming === 'approve'
              ? `Approve ${application.applicantName} for ${animalName}? ${animalName} is marked as adopted${otherRejected(otherPending)}. This can't be undone.`
              : `Reject ${application.applicantName}'s application for ${animalName}? This can't be undone.`}
          </p>
          <div className="confirm-actions">
            <button type="button" className={`button button-small ${confirming === 'reject' ? 'button-danger-solid' : ''}`} disabled={busy}
                    onClick={() => decide(confirming === 'approve')}>
              {confirming === 'approve' ? 'Approve' : 'Reject'}
            </button>
            <button type="button" className="button button-ghost button-small" onClick={() => setConfirming(null)}>Cancel</button>
          </div>
        </div>
      )}
      {error && <p className="status status-error" role="alert">{error}</p>}
    </li>
  )
}

function otherRejected(otherPending: number | null): string {
  if (otherPending === null) return ' and its other waiting applications are rejected'
  if (otherPending === 0) return ''
  return otherPending === 1 ? ' and the other waiting application is rejected' : ` and the other ${otherPending} waiting applications are rejected`
}
