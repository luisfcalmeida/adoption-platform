import type { Animal } from '../types'
import { photoOf } from '../format'
import { PawIcon } from './Icons'

const TINTS = ['tint-mint', 'tint-butter', 'tint-lilac'] as const

/** The animal's photo, or a tinted placeholder with a paw (the tint follows the id, so it stays the same). */
export function AnimalPhoto({ animal, className = '', eager = false }: { animal: Animal; className?: string; eager?: boolean }) {
  const photo = photoOf(animal)
  if (photo === null) {
    return (
      <div className={`photo photo-placeholder ${TINTS[animal.id % TINTS.length]} ${className}`} role="img"
           aria-label={`No photo of ${animal.name}`}>
        <PawIcon />
      </div>
    )
  }
  return (
    <div className={`photo ${className}`}>
      <img src={photo} alt={`Photo of ${animal.name}`} loading={eager ? 'eager' : 'lazy'} decoding={eager ? 'sync' : 'async'}
           fetchPriority={eager ? 'high' : 'auto'} />
    </div>
  )
}
