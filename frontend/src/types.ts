// The API's JSON shapes (see /swagger-ui.html).

export type AdoptionStatus = 'AVAILABLE' | 'ADOPTED'
export type Species = 'DOG' | 'CAT' | 'OTHER'
export type Size = 'SMALL' | 'MEDIUM' | 'LARGE' | 'GIANT'
export type Sex = 'MALE' | 'FEMALE'

export interface Animal {
  id: number
  name: string
  description: string | null
  photoUrl: string | null
  species: Species
  size: Size | null
  sex: Sex
  birthDate: string | null
  adoptionStatus: AdoptionStatus
  association: { id: number; name: string }
}

export interface Page<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface NewApplication {
  applicantName: string
  applicantEmail: string
  applicantPhone?: string
  message?: string
}

/** Narrows the public animal list. Each field is optional. */
export interface AnimalFilter {
  species?: Species
  animalSize?: Size
  adoptionStatus?: AdoptionStatus
}
