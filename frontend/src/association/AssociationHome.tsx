import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { api, ApiError } from '../api'
import { useAccount, useSignedInAccount } from './AccountContext'
import { SparkIcon } from '../components/Icons'

/** The association's start page: a greeting and what's waiting for it. */
export function AssociationHome() {
  const account = useSignedInAccount()
  const { sessionEnded } = useAccount()
  const [counts, setCounts] = useState<{ animals: number; pending: number } | null>(null)

  useEffect(() => {
    let current = true
    Promise.all([api.myAnimalCount(), api.myPendingApplicationCount()])
      .then(([animals, pending]) => current && setCounts({ animals, pending }))
      .catch((e: unknown) => {
        if (current && e instanceof ApiError && e.status === 401) {
          sessionEnded()
        }
      })
    return () => {
      current = false
    }
  }, [sessionEnded])

  return (
    <div className="wrap area">
      <p className="say-hello serif">Welcome back,</p>
      <h1 className="area-title">{account.name}</h1>
      <div className="stats">
        <Link to="/association/animals" className="stat stat-link tint-mint">
          <span className="stat-number">{counts ? counts.animals : '–'}</span>
          <span>{counts?.animals === 1 ? 'animal listed' : 'animals listed'}: add, edit, mark as adopted</span>
        </Link>
        <Link to="/association/applications" className="stat stat-link tint-butter">
          <span className="stat-number">{counts ? counts.pending : '–'}</span>
          <span>{counts?.pending === 1 ? 'application waiting' : 'applications waiting'} for your answer</span>
        </Link>
        <Link to="/association/account" className="stat stat-link tint-lilac">
          <span className="stat-number"><SparkIcon /></span>
          <span>Your account: password, where you're logged in, logging out</span>
        </Link>
      </div>
    </div>
  )
}
