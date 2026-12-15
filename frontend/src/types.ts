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

/** What a logged-in association still has to do before it has full access. */
export type NextStep = 'CHANGE_PASSWORD' | 'SET_UP_TOTP' | 'ENTER_TOTP_CODE' | 'NONE'

export interface Account {
  id: number
  name: string
  email: string
  mustChangePassword: boolean
  totpSetUp: boolean
  nextStep: NextStep
}

export interface TotpSetup {
  secret: string
  otpauthUri: string
}

/** One place the association is logged in. `id` is a handle for ending it, not the session token. */
export interface Session {
  id: string
  loggedInAt: string
  lastActiveAt: string
  clientIp: string | null
  userAgent: string | null
  current: boolean
}

export type ApplicationStatus = 'PENDING' | 'APPROVED' | 'REJECTED'

/** An adoption application, as its animal's association sees it (with the applicant's contact details). */
export interface Application {
  id: number
  applicantName: string
  applicantEmail: string
  applicantPhone: string | null
  message: string | null
  status: ApplicationStatus
  createdAt: string
  reviewedAt: string | null
  animalId: number
}

/** What an association sends to create or replace an animal. */
export interface AnimalInput {
  name: string
  description: string | null
  photoUrl: string | null
  species: Species
  size: Size | null
  sex: Sex
  birthDate: string | null
}
