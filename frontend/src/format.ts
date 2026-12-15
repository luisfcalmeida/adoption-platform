import type { Animal } from './types'

const LABELS: Record<string, string> = {
  DOG: 'Dog', CAT: 'Cat', OTHER: 'Other',
  SMALL: 'Small', MEDIUM: 'Medium', LARGE: 'Large', GIANT: 'Giant',
  MALE: 'Male', FEMALE: 'Female',
  AVAILABLE: 'Available', ADOPTED: 'Adopted',
}

export function label(value: string | null): string {
  // Own keys only: a value like "__proto__" from the network must not reach Object.prototype.
  if (value === null) {
    return 'Unknown'
  }
  return Object.hasOwn(LABELS, value) ? LABELS[value]! : value
}

/** "3 years", "7 months", or null without a birth date. */
export function age(birthDate: string | null, today: Date = new Date()): string | null {
  if (!birthDate || !/^\d{4}-\d{2}-\d{2}$/.test(birthDate)) {
    return null
  }
  const [year, month, day] = birthDate.split('-').map(Number) as [number, number, number]
  let months = (today.getFullYear() - year) * 12 + (today.getMonth() + 1 - month)
  if (today.getDate() < day) {
    months -= 1
  }
  if (months < 0) {
    return null
  }
  if (months < 12) {
    return months <= 1 ? (months === 1 ? '1 month' : 'Under a month') : `${months} months`
  }
  const years = Math.floor(months / 12)
  return years === 1 ? '1 year' : `${years} years`
}

/** Only the API's own photos: anything else (other sites, odd values) shows the placeholder. */
export function photoOf(animal: Animal): string | null {
  return animal.photoUrl && /^\/images\/[A-Za-z0-9._-]+$/.test(animal.photoUrl) ? animal.photoUrl : null
}
