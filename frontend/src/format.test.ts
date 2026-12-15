import { describe, expect, it } from 'vitest'
import { age, label, photoOf } from './format'
import { testAnimal } from './test-data'

describe('age', () => {
  const today = new Date(2026, 11, 15)
  it('counts years and months', () => {
    expect(age('2023-05-10', today)).toBe('3 years')
    expect(age('2025-12-15', today)).toBe('1 year')
    expect(age('2026-05-16', today)).toBe('6 months')
    expect(age('2026-11-15', today)).toBe('1 month')
    expect(age('2026-12-01', today)).toBe('Under a month')
  })
  it('gives null for no date, a malformed one or the future', () => {
    expect(age(null, today)).toBeNull()
    expect(age('15/12/2020', today)).toBeNull()
    expect(age('2027-01-01', today)).toBeNull()
  })
})

describe('photoOf', () => {
  it('only uses the API own photos', () => {
    expect(photoOf(testAnimal())).toBe('/images/luna.jpg')
    expect(photoOf(testAnimal({ photoUrl: 'https://evil.example/x.jpg' }))).toBeNull()
    expect(photoOf(testAnimal({ photoUrl: '/images/../api/x' }))).toBeNull()
    expect(photoOf(testAnimal({ photoUrl: 'string' }))).toBeNull()
    expect(photoOf(testAnimal({ photoUrl: null }))).toBeNull()
  })
})

describe('label', () => {
  it('names enum values and leaves unknown ones as they are', () => {
    expect(label('GIANT')).toBe('Giant')
    expect(label(null)).toBe('Unknown')
    expect(label('NEW_VALUE')).toBe('NEW_VALUE')
    expect(label('__proto__')).toBe('__proto__')
  })
})
