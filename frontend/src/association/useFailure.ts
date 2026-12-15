import { useCallback } from 'react'
import { ApiError } from '../api'
import { useAccount } from './AccountContext'
import { problem } from './fields'

/**
 * Turns a failed API call into a message for the page; a 401 (the session ended) goes back to the login
 * instead and gives null.
 */
export function useFailure(): (e: unknown, fallback?: string) => string | null {
  const { sessionEnded } = useAccount()
  return useCallback((e: unknown, fallback?: string) => {
    if (e instanceof ApiError && e.status === 401) {
      sessionEnded()
      return null
    }
    return problem(e, fallback)
  }, [sessionEnded])
}
