import type { ReactNode } from 'react'

export function Loading({ what }: { what: string }) {
  return <p className="status" role="status">Loading {what}…</p>
}

export function ErrorMessage({ children }: { children: ReactNode }) {
  return <p className="status status-error" role="alert">{children}</p>
}

/** Grey card shapes while the list loads, so the page doesn't jump when it arrives. */
export function CardSkeletons({ count }: { count: number }) {
  return (
    <div className="animal-grid" role="status" aria-label="Loading animals">
      {Array.from({ length: count }, (_, index) => (
        <div key={index} className="card card-skeleton" aria-hidden="true">
          <div className="photo shimmer" />
          <div className="line shimmer" />
          <div className="line short shimmer" />
        </div>
      ))}
    </div>
  )
}
