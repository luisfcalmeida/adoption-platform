import { Link, Outlet, ScrollRestoration, useNavigation } from 'react-router'
import { PawIcon } from './Icons'

export function Layout() {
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
          <div className="nav-links">
            <a href="/#animals" className="nav-link">Animals</a>
            <a href="/#how" className="nav-link">How it works</a>
            <a href="/#associations" className="nav-cta">For associations</a>
          </div>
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
              <li><a href="/#associations">For associations</a></li>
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
