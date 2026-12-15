import { Link, NavLink, Outlet, ScrollRestoration, useLocation, useNavigate, useNavigation } from 'react-router'
import { AccountProvider, useAccount } from '../association/AccountContext'
import { PawIcon } from './Icons'

export function Layout() {
  return (
    <AccountProvider>
      <Page />
    </AccountProvider>
  )
}

function Page() {
  const navigation = useNavigation()
  return (
    <div className="app">
      {navigation.state === 'loading' && <div className="progress-bar" role="progressbar" aria-label="Loading page" />}
      <a className="skip-link" href="#main">Skip to content</a>
      <header className="nav-wrap">
        <nav className="nav" aria-label="Main">
          <Link to="/" className="brand">
            <span className="logo"><PawIcon /></span>
            Adoption Platform
          </Link>
          <NavLinks />
        </nav>
      </header>
      <main id="main" tabIndex={-1}><Outlet /></main>
      <footer className="footer">
        <div className="wrap">
          <div className="footer-top">
            <p className="footer-title">Every animal here deserves a <em className="serif">second chance</em>.</p>
            <ul className="footer-links">
              <li><a href="/#animals">Animals</a></li>
              <li><a href="/#how">How it works</a></li>
              <li><Link to="/association">For associations</Link></li>
            </ul>
          </div>
          <p className="footer-word" aria-hidden="true">adopt.</p>
          <div className="footer-fine">
            <span>Animals are listed by rescue associations.</span>
            <span>A portfolio project. No tracking, no cookies beyond what the site needs.</span>
          </div>
        </div>
      </footer>
      <ScrollRestoration />
    </div>
  )
}

/** The public links; on the associations' pages, once logged in, their area and a visible logout (ASVS V7.4.4). */
function NavLinks() {
  const { state, logOut } = useAccount()
  const { pathname } = useLocation()
  const navigate = useNavigate()
  const signedIn = state.status === 'signed-in' && state.account.nextStep === 'NONE'
  if (signedIn && pathname.startsWith('/association')) {
    return (
      <div className="nav-links">
        <NavLink to="/association/animals" className="nav-link">Animals</NavLink>
        <NavLink to="/association/applications" className="nav-link">Applications</NavLink>
        <NavLink to="/association/account" className="nav-link">Account</NavLink>
        <button type="button" className="nav-cta" onClick={async () => {
          await logOut()
          navigate('/association/sign-in', { replace: true })
        }}>Log out</button>
      </div>
    )
  }
  return (
    <div className="nav-links">
      <a href="/#animals" className="nav-link">Animals</a>
      <a href="/#how" className="nav-link">How it works</a>
      <Link to={signedIn ? '/association' : '/association/sign-in'} className="nav-cta">
        {signedIn ? 'Your area' : 'For associations'}
      </Link>
    </div>
  )
}
