# Input validation and limits

Every request body and parameter is checked on the server (Jakarta Bean Validation on the request records in `dto/`, plus the services' business rules). The web pages repeat some limits for a better experience, but never replace the server's checks. Anything invalid answers `400` with the field names and messages (never the submitted values), in English.

## Request bodies

All bodies: JSON only, at most **64 KB** (`RequestBodySizeLimitFilter`, `413` above it). Unknown fields are ignored; fields that only the server sets (an `associationId`, a status on creation) are never read from the body.

### Animals: `POST /api/animals`, `PUT /api/animals/{id}`

| Field | Required | Rule |
|---|---|---|
| `name` | yes | Not blank, at most 50 characters |
| `species` | yes | `DOG`, `CAT` or `OTHER` |
| `sex` | yes | `MALE` or `FEMALE` |
| `size` | no | `SMALL`, `MEDIUM`, `LARGE` or `GIANT` |
| `birthDate` | no | ISO date (`2024-03-01`), today or earlier |
| `description` | no | At most 2000 characters |
| `photoUrl` | no | At most 500 characters; an `https://` URL without spaces, quotes, `<`, `>` or `\`, or a bundled photo `/images/<name>.(jpg\|jpeg\|png\|webp)` |

`PUT` replaces the whole animal: optional fields left out are cleared. `PATCH /api/animals/{id}/status` takes `{"adoptionStatus"}`: `AVAILABLE` or `ADOPTED`, required.

### Adoption applications: `POST /api/animals/{animalId}/applications`

| Field | Required | Rule |
|---|---|---|
| `applicantName` | yes | Not blank, at most 100 characters |
| `applicantEmail` | yes | Not blank, a valid email address, at most 254 characters; stored in lowercase |
| `applicantPhone` | no | At most 20 characters; digits with single spaces, optionally starting with `+`, at least 6 digits |
| `message` | no | At most 2000 characters |

### Login and account

| Request | Field | Rule |
|---|---|---|
| `POST /api/auth/login` | `email` | Not blank, a valid email address, at most 254 characters (compared in lowercase) |
| | `password` | Not empty, at most 128 characters (checked exactly as typed, never trimmed) |
| `POST /api/auth/password` | `currentPassword` | Not empty, at most 128 characters |
| | `newPassword` | Not empty, at most 128 characters, and the password policy: 15 to 64 characters and at most 72 bytes in UTF-8, not one of about 11,000 common passwords, no platform words, not the account's name or email, different from the current one |
| `POST /api/auth/totp`, `/totp/setup/confirm` | `code` | Exactly 6 digits |
| `POST /api/auth/sessions/{id}/end`, `/end-others` | `password` | Not empty, at most 128 characters |

## Query and path parameters

| Parameter | Rule |
|---|---|
| `page` | Integer, 0 or more (default 0) |
| `size` | Integer, 1 to 100 (default 20) |
| `species`, `animalSize`, `adoptionStatus` (animal list) | One of the enum values above |
| `status` (application lists) | `PENDING`, `APPROVED` or `REJECTED` |
| Path ids | Numbers; anything else answers `400` |

## Rules between fields and records (V2.1.2, V2.2.3)

No rule compares two fields of the same request. The rules that combine a request with stored data are:

- An application is accepted only for an animal that is `AVAILABLE` (`409` otherwise).
- One email address can have only one *pending* application per animal (`409`; enforced by the service and by a unique index on `(animal_id, lower(applicant_email))` for pending rows).
- Only a pending application can be approved or rejected (`409`).
- Approving an application marks its animal as adopted and rejects the animal's other pending applications, in one transaction. Marking an animal as adopted also rejects its pending applications.
- An animal with applications can't be deleted (`409`): it's marked as adopted instead, so its applications keep their animal.
- An association can only change its own animals and see or decide applications for them (`403`; see the README's Authorization section).
- Concurrent changes to the same animal or application are caught by optimistic locking (`409`).

## Business limits (V2.1.3)

| Limit | Value | Where |
|---|---|---|
| API requests per client IP | 120 per minute | `RateLimitFilter` (`RATE_LIMIT_API_REQUESTS`) |
| Applications submitted per client IP | 10 per hour | `RateLimitFilter` (`RATE_LIMIT_APPLICATION_REQUESTS`) |
| Login attempts per client IP | 10 per 15 minutes | `RateLimitFilter` |
| Password attempts per account (login, re-authentication, password change) | 10 per 15 minutes | `LoginAttemptLimiter` |
| TOTP codes per account | 5 per 15 minutes | `LoginAttemptLimiter` |
| Pending applications per email and animal | 1 | Service and unique index |
| Items per page | 100 | Controllers |
| Sessions per account | 10 (the least recently used one ends) | `AccountSessions` |
| Session lifetime | 30 minutes idle, 12 hours in total | Spring Session, `AbsoluteSessionTimeoutFilter` |
| Initial password from the operator | Valid 24 hours | `InitialPasswords` |
| Clients tracked by the rate limiters | 10,000 (idle ones are dropped first) | `RateLimiter` |

Over a rate limit the API answers `429` with `Retry-After`. Accounts are never locked: attempts refill over time. Swagger UI and photos are not rate limited.

## Expensive operations (V15.1.3)

| Operation | Why it costs | How it's kept in check |
|---|---|---|
| Password checks (login, re-authentication, password change) | BCrypt with cost 12, about a quarter of a second of CPU each | Per-IP and per-account attempt limits above; login with an unknown email also runs a BCrypt check, so timing doesn't reveal accounts |
| `GET /api/animals/{animalId}/applications` | Not paginated: returns all of an animal's applications | Only the animal's own association can call it; an animal gets few applications (one pending per email, 10 per hour per IP). The web pages use the paginated `GET /api/me/applications` instead |
| The associations' applications page | Loads all of the association's animals (in requests of 100, at most 20 of them) to show animal names | Bounded by the association's own animal count |
| Common-password check | About 11,000 entries | Loaded once into memory at startup |
| Retention job | One `DELETE` per day (and at startup) | Indexed by status; runs once |
