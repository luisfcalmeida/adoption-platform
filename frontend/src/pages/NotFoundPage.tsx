import { Link } from 'react-router'
import { PawIcon } from '../components/Icons'

export function NotFoundPage() {
  return (
    <section className="wrap not-found">
      <PawIcon className="not-found-paw" />
      <h1>Page not found</h1>
      <p>This page doesn't exist, or the animal is no longer listed.</p>
      <Link to="/" className="button">See all animals</Link>
    </section>
  )
}
