import { useEffect } from 'react'
import { Navigate, NavLink, Outlet, useLocation } from 'react-router'
import { useAccount } from './AccountContext'
import { ErrorMessage, Loading } from '../components/Status'

export const SIGN_IN = '/association/sign-in'

/** The associations' pages: only with full access (password and TOTP code); otherwise the sign-in page. */
export function AssociationArea() {
  const { state, load } = useAccount()
  const { pathname } = useLocation()

  useEffect(() => {
    load()
  }, [load])

  useEffect(() => {
    document.title = 'For associations · Adoption Platform'
    return () => {
      document.title = 'Adoption Platform'
    }
  }, [])

  if (state.status === 'unknown' || state.status === 'loading') {
    return <div className="wrap page-top"><Loading what="your account" /></div>
  }
  if (state.status === 'error') {
    return <div className="wrap page-top"><ErrorMessage>Could not reach the server: {state.message}</ErrorMessage></div>
  }
  const fullAccess = state.status === 'signed-in' && state.account.nextStep === 'NONE'
  if (pathname !== SIGN_IN && !fullAccess) {
    return <Navigate to={SIGN_IN} replace state={{ from: pathname }} />
  }
  if (pathname === SIGN_IN) {
    return <Outlet />
  }
  return (
    <>
      {/* On phones the navigation bar has no room for these links. */}
      <nav className="area-nav" aria-label="Your area">
        <NavLink to="/association" end>Home</NavLink>
        <NavLink to="/association/animals">Animals</NavLink>
        <NavLink to="/association/applications">Applications</NavLink>
        <NavLink to="/association/account">Account</NavLink>
      </nav>
      <Outlet />
    </>
  )
}
