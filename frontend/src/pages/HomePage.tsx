import { useEffect, useState } from 'react'
import { Link, useLocation, useSearchParams, useViewTransitionState } from 'react-router'
import { api, ApiError } from '../api'
import type { Animal, AnimalFilter, Page, Size, Species } from '../types'
import { age, label, photoOf } from '../format'
import { AnimalPhoto } from '../components/AnimalPhoto'
import { CardSkeletons, ErrorMessage } from '../components/Status'
import { ArrowIcon, PawIcon, SearchIcon, SparkIcon } from '../components/Icons'

export const PAGE_SIZE = 12

const SPECIES: readonly Species[] = ['DOG', 'CAT', 'OTHER']
const SIZES: readonly Size[] = ['SMALL', 'MEDIUM', 'LARGE', 'GIANT']
const SPECIES_TABS: ReadonlyArray<[Species | null, string]> = [[null, 'All'], ['DOG', 'Dogs'], ['CAT', 'Cats'], ['OTHER', 'Other']]

function oneOf<T extends string>(values: readonly T[], value: string | null): T | undefined {
  return values.find((candidate) => candidate === value)
}

/** The list's state lives in the address (?species=&size=&available=1&page=), so it can be shared and reloaded. */
function useListState() {
  const [params, setParams] = useSearchParams()
  const species = oneOf(SPECIES, params.get('species'))
  const size = oneOf(SIZES, params.get('size'))
  const availableOnly = params.get('available') === '1'
  const page = Math.max(0, Number.parseInt(params.get('page') ?? '0', 10) || 0)

  function update(changes: { species?: Species | null; size?: Size | null; availableOnly?: boolean; page?: number }) {
    const next = new URLSearchParams()
    const nextSpecies = changes.species === undefined ? species : changes.species
    const nextSize = changes.size === undefined ? size : changes.size
    const nextAvailable = changes.availableOnly ?? availableOnly
    const nextPage = changes.page ?? 0
    if (nextSpecies) next.set('species', nextSpecies)
    if (nextSize) next.set('size', nextSize)
    if (nextAvailable) next.set('available', '1')
    if (nextPage > 0) next.set('page', String(nextPage))
    setParams(next, { preventScrollReset: true })
  }

  const filter: AnimalFilter = { species, animalSize: size, ...(availableOnly && { adoptionStatus: 'AVAILABLE' }) }
  return { species, size, availableOnly, page, filter, update }
}

export function HomePage() {
  const list = useListState()
  const { hash } = useLocation()

  // Links like /#animals: the router doesn't scroll to the anchor by itself.
  useEffect(() => {
    if (hash.length <= 1) {
      return
    }
    // After the fonts arrive: they change the height of everything above the anchor.
    const fontsReady = 'fonts' in document ? document.fonts.ready : Promise.resolve()
    // Instant: a smooth scroll gets cut short while the page is still being put together.
    void fontsReady.then(() => document.getElementById(decodeURIComponent(hash.slice(1)))?.scrollIntoView({ behavior: 'instant' }))
  }, [hash])

  return (
    <>
      <Hero onSearch={(species, size) => {
        list.update({ species, size })
        document.getElementById('animals')?.scrollIntoView({ behavior: 'smooth' })
      }} species={list.species} size={list.size} />
      <Marquee />
      <HowItWorks />
      <AnimalList list={list} />
    </>
  )
}

function Hero({ onSearch, species, size }: { onSearch: (species: Species | null, size: Size | null) => void; species?: Species; size?: Size }) {
  const [featured, setFeatured] = useState<Page<Animal> | null>(null)
  const [wantedSpecies, setWantedSpecies] = useState<string>(species ?? '')
  const [wantedSize, setWantedSize] = useState<string>(size ?? '')

  useEffect(() => {
    let current = true
    api.animals(0, PAGE_SIZE, { adoptionStatus: 'AVAILABLE' })
      .then((data) => current && setFeatured(data))
      .catch(() => undefined) // The hero is decoration: the list below reports errors.
    return () => {
      current = false
    }
  }, [])

  const withPhotos = featured?.content.filter((animal) => photoOf(animal) !== null).slice(0, 3) ?? []
  const star = withPhotos[0]

  return (
    <section className="wrap hero" aria-labelledby="hero-title">
      <div className="hero-text">
        {/* Always takes its place, so the page doesn't shift when the count arrives. */}
        <p className={`eyebrow ${featured && featured.totalElements > 0 ? '' : 'is-pending'}`}>
          <b>{featured?.totalElements ?? 0} available</b> Rescue animals looking for a home
        </p>
        <h1 id="hero-title">Someone's waiting to come <em className="serif">home</em> with you.</h1>
        <svg className="squiggle" viewBox="0 0 400 18" preserveAspectRatio="none" aria-hidden="true">
          <path d="M2 12 C 60 2, 110 16, 170 8 S 280 2, 330 10 S 390 12, 398 6" />
        </svg>
        <p className="hero-lead">
          Meet dogs, cats and other animals looked after by rescue associations. Read their story, and apply to adopt in two minutes.
        </p>
        <form className="search" role="search" aria-label="Find an animal"
              onSubmit={(event) => {
                event.preventDefault()
                onSearch(oneOf(SPECIES, wantedSpecies) ?? null, oneOf(SIZES, wantedSize) ?? null)
              }}>
          <label className="search-field">
            <span>Species</span>
            <select value={wantedSpecies} onChange={(event) => setWantedSpecies(event.target.value)}>
              <option value="">Any animal</option>
              {SPECIES.map((value) => <option key={value} value={value}>{label(value)}</option>)}
            </select>
          </label>
          <span className="search-sep" aria-hidden="true" />
          <label className="search-field">
            <span>Size</span>
            <select value={wantedSize} onChange={(event) => setWantedSize(event.target.value)}>
              <option value="">Any size</option>
              {SIZES.map((value) => <option key={value} value={value}>{label(value)}</option>)}
            </select>
          </label>
          <button type="submit" className="search-go"><SearchIcon />Find a friend</button>
        </form>
      </div>
      <div className="hero-art" aria-hidden="true">
        {[0, 1, 2].map((slot) => {
          const animal = withPhotos[slot]
          return (
            <div key={slot} className={`art art-${slot + 1} ${animal ? '' : `art-empty tint-${['mint', 'butter', 'lilac'][slot]}`}`}>
              {animal ? <img src={photoOf(animal)!} alt="" /> : <PawIcon />}
            </div>
          )
        })}
        {star && (
          <Link to={`/animals/${star.id}`} className="sticker" tabIndex={-1}>
            <img src={photoOf(star)!} alt="" />
            <span><b>{star.name}{age(star.birthDate) ? `, ${age(star.birthDate)}` : ''}</b><small>Ready to meet you</small></span>
          </Link>
        )}
        <SparkIcon className="spark spark-1" />
        <SparkIcon className="spark spark-2" />
      </div>
    </section>
  )
}

const MARQUEE: ReadonlyArray<[string, boolean]> = [['Dogs', false], ['second chances', true], ['Cats', false], ['forever homes', true], ['Rabbits', false], ['new friends', true]]

function Marquee() {
  const words = [...MARQUEE, ...MARQUEE, ...MARQUEE, ...MARQUEE]
  return (
    <div className="marquee" aria-hidden="true">
      <div className="marquee-track">
        {words.map(([word, italic], index) => (
          <span key={index} className="marquee-item">
            {italic ? <em className="serif">{word}</em> : word}
            <SparkIcon />
          </span>
        ))}
      </div>
    </div>
  )
}

function HowItWorks() {
  return (
    <section className="wrap block" id="how" aria-labelledby="how-title">
      <div className="section-head">
        <h2 id="how-title">Adoption, <em className="serif">simply</em>.</h2>
        <p>No accounts and no fees on this site. The association that cares for the animal takes it from there.</p>
      </div>
      <ol className="bento">
        <li className="tile tint-mint"><span className="tile-n">1</span><div><h3>Browse</h3><p>Filter by species and size, and open a profile to meet them.</p></div></li>
        <li className="tile tint-butter"><span className="tile-n">2</span><div><h3>Apply</h3><p>Your name and email are enough. Add a few words about your home.</p></div></li>
        <li className="tile tint-lilac"><span className="tile-n">3</span><div><h3>Meet</h3><p>The association contacts you to arrange a visit.</p></div></li>
        <li className="tile tile-dark" id="associations">
          <span className="tile-n"><SparkIcon /></span>
          <div>
            <h3>Run a rescue?</h3>
            <p>Associations list their animals and review applications here, with a two-step login.</p>
            <Link to="/association/sign-in" className="tile-link">Log in →</Link>
          </div>
        </li>
      </ol>
    </section>
  )
}

function AnimalList({ list }: { list: ReturnType<typeof useListState> }) {
  const [result, setResult] = useState<Page<Animal> | null>(null)
  const [error, setError] = useState<string | null>(null)
  const { page, filter } = list
  const filterKey = JSON.stringify(filter)

  useEffect(() => {
    let current = true
    setResult(null)
    setError(null)
    api.animals(page, PAGE_SIZE, JSON.parse(filterKey) as AnimalFilter)
      .then((data) => current && setResult(data))
      .catch((e: unknown) => current && setError(e instanceof ApiError ? e.message : 'Something went wrong.'))
    return () => {
      current = false
    }
  }, [page, filterKey])

  const filtered = Boolean(list.species || list.size || list.availableOnly)

  return (
    <section className="wrap block" id="animals" aria-labelledby="animals-title">
      <div className="section-head">
        <h2 id="animals-title">Meet the <em className="serif">animals</em></h2>
      </div>
      <div className="filters">
        <div className="segmented" role="group" aria-label="Species">
          {SPECIES_TABS.map(([value, name]) => (
            <button key={name} type="button" aria-pressed={(list.species ?? null) === value}
                    onClick={() => list.update({ species: value })}>{name}</button>
          ))}
        </div>
        <label className="select-pill">
          <span className="visually-hidden">Size</span>
          <select value={list.size ?? ''} onChange={(event) => list.update({ size: oneOf(SIZES, event.target.value) ?? null })}>
            <option value="">Any size</option>
            {SIZES.map((value) => <option key={value} value={value}>{label(value)}</option>)}
          </select>
        </label>
        <button type="button" className="toggle" aria-pressed={list.availableOnly}
                onClick={() => list.update({ availableOnly: !list.availableOnly })}>
          <span className="toggle-track" aria-hidden="true" />Available only
        </button>
        {result && <span className="count" aria-live="polite">{result.totalElements} {result.totalElements === 1 ? 'animal' : 'animals'}</span>}
      </div>

      {error && <ErrorMessage>Could not load the animals: {error}</ErrorMessage>}
      {!error && !result && <CardSkeletons count={6} />}
      {result && result.content.length === 0 && (
        <div className="empty">
          <p>{filtered ? 'No animals match these filters.' : 'No animals here yet.'}</p>
          {filtered && <button type="button" className="button button-ghost" onClick={() => list.update({ species: null, size: null, availableOnly: false })}>Clear filters</button>}
        </div>
      )}
      {result && result.content.length > 0 && (
        <>
          <ul className="animal-grid">
            {result.content.map((animal) => <AnimalCard key={animal.id} animal={animal} />)}
          </ul>
          {result.totalPages > 1 && (
            <nav className="pager" aria-label="Pages">
              <button type="button" className="button button-ghost" onClick={() => list.update({ page: page - 1 })} disabled={page === 0}>Previous</button>
              <span>Page {page + 1} of {result.totalPages}</span>
              <button type="button" className="button button-ghost" onClick={() => list.update({ page: page + 1 })} disabled={page + 1 >= result.totalPages}>Next</button>
            </nav>
          )}
        </>
      )}
    </section>
  )
}

function AnimalCard({ animal }: { animal: Animal }) {
  const to = `/animals/${animal.id}`
  // The photo flies into the profile page: it carries the transition name only while going there.
  const opening = useViewTransitionState(to)
  const available = animal.adoptionStatus === 'AVAILABLE'
  const details = [label(animal.species), age(animal.birthDate)].filter(Boolean).join(' · ')
  return (
    <li className={`card ${available ? '' : 'card-adopted'}`}>
      <Link to={to} viewTransition className="card-link">
        <div className="card-photo">
          <AnimalPhoto animal={animal} className={`arch ${opening ? 'vt-photo' : ''}`} />
          <span className={`status-pill ${available ? 'is-available' : 'is-adopted'}`}>{label(animal.adoptionStatus)}</span>
        </div>
        <div className="card-body">
          <div>
            <h3>{animal.name}</h3>
            <p className="card-meta">{details}</p>
          </div>
          <span className="card-arrow" aria-hidden="true"><ArrowIcon /></span>
        </div>
        <p className="tags">
          <span>{label(animal.sex)}</span>
          {animal.size && <span>{label(animal.size)}</span>}
        </p>
      </Link>
    </li>
  )
}
