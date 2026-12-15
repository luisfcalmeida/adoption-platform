import { useEffect } from 'react'
import { Link, useLoaderData, type LoaderFunctionArgs } from 'react-router'
import { api, ApiError } from '../api'
import type { Animal } from '../types'
import { age, label } from '../format'
import { AnimalPhoto } from '../components/AnimalPhoto'
import { ErrorMessage } from '../components/Status'
import { ApplicationForm } from '../components/ApplicationForm'
import { NotFoundPage } from './NotFoundPage'

type Loaded = { animal: Animal } | { notFound: true } | { error: string }

/** Runs before the page shows. Never throws: a missing animal and a failed request are page states. */
export async function animalLoader({ params }: LoaderFunctionArgs): Promise<Loaded> {
  const id = params.id
  if (!id || !/^\d{1,18}$/.test(id)) {
    return { notFound: true }
  }
  try {
    return { animal: await api.animal(Number(id)) }
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) {
      return { notFound: true }
    }
    return { error: e instanceof ApiError ? e.message : 'Something went wrong.' }
  }
}

export function AnimalPage() {
  const loaded = useLoaderData<Loaded>()
  const animal = 'animal' in loaded ? loaded.animal : null

  useEffect(() => {
    document.title = animal ? `${animal.name} · Adoption Platform` : 'Adoption Platform'
    return () => {
      document.title = 'Adoption Platform'
    }
  }, [animal])

  if ('notFound' in loaded) {
    return <NotFoundPage />
  }
  if ('error' in loaded) {
    return <div className="wrap page-top"><ErrorMessage>Could not load this animal: {loaded.error}</ErrorMessage></div>
  }
  if (!animal) {
    return null
  }

  const available = animal.adoptionStatus === 'AVAILABLE'
  return (
    <article className="wrap profile-page" aria-labelledby="animal-name">
      <Link to="/#animals" className="back">← All animals</Link>
      <div className="profile">
        <div className="profile-main">
          <AnimalPhoto animal={animal} className="arch profile-photo vt-photo" eager />
          <p className="say-hello serif" aria-hidden="true">Say hello to</p>
          <div className="profile-title">
            <h1 id="animal-name">{animal.name}</h1>
            <span className={`status-pill static ${available ? 'is-available' : 'is-adopted'}`}>
              {available ? 'Available for adoption' : 'Adopted'}
            </span>
          </div>
          <dl className="facts">
            <div className="fact tint-mint"><dt>Species</dt><dd>{label(animal.species)}</dd></div>
            <div className="fact tint-butter"><dt>Age</dt><dd>{age(animal.birthDate) ?? 'Unknown'}</dd></div>
            <div className="fact tint-lilac"><dt>Sex</dt><dd>{label(animal.sex)}</dd></div>
            <div className="fact fact-plain"><dt>Size</dt><dd>{label(animal.size)}</dd></div>
          </dl>
          {animal.description && <p className="story">{animal.description}</p>}
          <div className="association">
            <span className="association-avatar" aria-hidden="true">{initials(animal.association.name)}</span>
            <div><small>Cared for by</small><p>{animal.association.name}</p></div>
          </div>
        </div>
        <aside className="profile-side">
          {available
            ? <ApplicationForm animal={animal} />
            : (
              <div className="panel adopted-panel">
                <h2>Happy ending</h2>
                <p className="status">{animal.name} has already found a home.</p>
                <Link to="/?available=1#animals" className="button">Meet animals still waiting</Link>
              </div>
            )}
        </aside>
      </div>
    </article>
  )
}

/** "Demo Rescue Association" → "DR". */
export function initials(name: string): string {
  const letters = name.split(/\s+/).filter(Boolean).map((word) => word[0]!.toUpperCase())
  return letters.slice(0, 2).join('') || '?'
}
