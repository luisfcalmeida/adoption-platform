import { createContext, useCallback, useContext, useMemo, useRef, useState, type ReactNode } from 'react'
import { api, ApiError } from '../api'
import type { Account } from '../types'

/**
 * Who is logged in, kept in memory only (never in localStorage or sessionStorage: ASVS V14.3.3). It's asked
 * from the API the first time an association page needs it, so the public pages never call /api/auth/me.
 */
type State =
  | { status: 'unknown' }
  | { status: 'loading' }
  | { status: 'signed-out'; reason?: 'expired' | 'logged-out' }
  | { status: 'signed-in'; account: Account }
  | { status: 'error'; message: string }

interface AccountContextValue {
  state: State
  /** Asks the API once; later calls do nothing until the state changes. */
  load: () => void
  /** After a step of the login: the API's latest view of the account. */
  setAccount: (account: Account) => void
  refresh: () => Promise<Account | null>
  /** An API call answered 401: the session ended (timeout, logout elsewhere, password changed). */
  sessionEnded: () => void
  logOut: () => Promise<void>
}

const AccountContext = createContext<AccountContextValue | null>(null)

export function AccountProvider({ children }: { children: ReactNode }) {
  const [state, setState] = useState<State>({ status: 'unknown' })
  const loading = useRef(false)

  const refresh = useCallback(async () => {
    try {
      const account = await api.me()
      setState({ status: 'signed-in', account })
      return account
    } catch (e) {
      if (e instanceof ApiError && (e.status === 401 || e.status === 403)) {
        setState({ status: 'signed-out' })
      } else {
        setState({ status: 'error', message: e instanceof ApiError ? e.message : 'Something went wrong.' })
      }
      return null
    }
  }, [])

  const load = useCallback(() => {
    if (loading.current) {
      return
    }
    loading.current = true
    setState((previous) => (previous.status === 'unknown' ? { status: 'loading' } : previous))
    void refresh()
  }, [refresh])

  const value = useMemo<AccountContextValue>(() => ({
    state,
    load,
    refresh,
    setAccount: (account) => {
      loading.current = true
      setState({ status: 'signed-in', account })
    },
    sessionEnded: () => setState({ status: 'signed-out', reason: 'expired' }),
    logOut: async () => {
      try {
        await api.logout()
      } catch {
        // Already logged out (401) or offline: the page forgets the account either way.
      }
      setState({ status: 'signed-out', reason: 'logged-out' })
    },
  }), [state, load, refresh])

  return <AccountContext.Provider value={value}>{children}</AccountContext.Provider>
}

export function useAccount(): AccountContextValue {
  const value = useContext(AccountContext)
  if (!value) {
    throw new Error('useAccount needs an AccountProvider')
  }
  return value
}

/** The logged-in account on a page that only renders for one (inside AssociationArea). */
export function useSignedInAccount(): Account {
  const { state } = useAccount()
  if (state.status !== 'signed-in') {
    throw new Error('Only for signed-in pages')
  }
  return state.account
}
