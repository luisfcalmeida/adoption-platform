# Animal Adoption Platform

A web platform that connects animal rescue associations with people looking to adopt.

**Live site:** https://adoption-platform-2vli.onrender.com

**API:** https://adoption-platform-2vli.onrender.com/api/animals

**API docs (Swagger UI):** https://adoption-platform-2vli.onrender.com/swagger-ui.html

> Hosted on a free tier: the first request after a period of inactivity may take up to a minute.

## How to run locally
- Prerequisites: Java 21, Docker, Node.js 24 (for the web pages)
- Copy `.env.example` to `.env` and fill in `DB_PASSWORD` and `TOTP_ENCRYPTION_KEY` (32 random bytes in Base64; `.env.example` shows how to generate it)
- Run `docker compose up -d`
- Run `./gradlew bootRun`
- Open `http://localhost:8080/api/animals`

**Web pages (React, in `frontend/`):**
- While working on them: `cd frontend`, `npm ci`, `npm run dev`, and open the address Vite prints (`http://localhost:5173`). Vite forwards `/api` and `/images` to the app on port 8080, so the browser sees one origin.
- As in production: `cd frontend`, `npm ci`, `npm run build`, then `./gradlew bootRun` and open `http://localhost:8080`. The build goes into the jar and Spring Boot serves it (the Dockerfile does this on every deploy).
- Tests: `npm test` in `frontend/`.

## Web pages
The React app is served by Spring Boot from the same origin as the API, so it needs no CORS and the session and CSRF cookies work as they are (separate hosts under `onrender.com` would be different sites, and browsers wouldn't send the cookies).

- `/`: a short introduction with how adoption works, then the animals, 12 per page, filtered by species, size and "available only". The filters live in the address (`/?species=CAT&size=SMALL&available=1&page=1`), so a filtered list can be shared or reloaded.
- `/animals/{id}`: an animal's profile and, while it's available, the adoption application form (name, email, optional phone and message; the same limits as the API, the API's field errors shown next to each field, and what happens next once it's sent).
- `/association/sign-in`: the associations' login, one step at a time as the API's `nextStep` says: email and password; on the first login a new password (the operator's one isn't asked twice) and adding the account to an authenticator app; then the app's 6-digit code. The authenticator setup shows the `otpauth://` link as a QR code drawn on the page as SVG (with [qrcode-generator](https://github.com/kazuhikoarase/qrcode-generator), MIT): the secret never goes to another site or into an image file, and the key is also shown as text for typing in.
- `/association`: the association's start page, with how many animals it lists and how many applications wait for an answer.
- `/association/animals`: the association's animals, with Edit, Mark adopted (after a confirmation that says its pending applications are rejected), Mark available and Delete (after a confirmation; an animal with applications can't be deleted, and the page says to mark it as adopted instead). `/association/animals/new` and `/association/animals/{id}` are the form to add or edit one: name, species, sex, optional size, birth date and description, with the API's limits and its field errors next to each field. There's no photo upload yet: editing keeps an animal's existing photo (the API's `PUT` clears fields that are left out, so the form sends it back unchanged).
- `/association/applications`: applications for the association's animals, waiting ones first (tabs for approved, rejected and all, kept in the address), with the applicant's email and phone as `mailto:` and `tel:` links and their message. Approving and rejecting ask for a confirmation that says what else happens (approving marks the animal as adopted and rejects its other waiting applications).
- `/association/account`: change the password, see where the account is logged in (browser, IP, when) and end one or all other sessions (with the password), and log out.

The associations' pages ask the API who is logged in (`GET /api/auth/me`) only when they're opened, and keep that in memory only; a `401` from any call goes back to the login with a message. Password fields are `type=password` with a show/hide button, accept pasting and password managers (`autocomplete` set to `current-password` or `new-password`), and are never trimmed; the code field uses `autocomplete="one-time-code"` and a numeric keyboard. Logging out is in the navigation bar on every associations' page.

The pages follow the system's light or dark mode, work from phone to desktop, and use view transitions (the photo moves from the card into the profile). Animations are turned off for people who ask their system for reduced motion. The fonts (Bricolage Grotesque, Inter, Instrument Serif; all under the SIL Open Font License) are bundled into the build and served by the app.

Everything from the API is shown as text (React escapes it; no HTML is ever inserted). Photos are only shown from the app's own `/images/`. Nothing is stored in the browser (no `localStorage`, `sessionStorage` or IndexedDB; the account and the TOTP secret during setup are only kept in memory) and there are no analytics or third-party scripts.

## API endpoints
Browsing animals and submitting an application are public. Every other endpoint needs an association to be logged in (see [Authentication](#authentication)); without a session it answers `401`. An association can only change its own animals and see or review applications for them; anything of another association answers `403` (see [Authorization](#authorization)). Every `POST`, `PUT`, `PATCH` and `DELETE` also needs the CSRF token, or it answers `403`.

- `GET /api/animals?page=0&size=20`: returns one page of animals, ordered by id. `page` starts at 0 (default 0); `size` is 1 to 100 (default 20). Optional filters: `species` (`DOG`, `CAT`, `OTHER`), `animalSize` (`SMALL`, `MEDIUM`, `LARGE`, `GIANT`; `size` is the page size) and `adoptionStatus` (`AVAILABLE`, `ADOPTED`). The response is `{"content": [...], "page": 0, "size": 20, "totalElements": 42, "totalPages": 3}` (400 if `page` or `size` is out of range, or a filter isn't one of its values)
- `GET /api/animals/{id}`: returns a single animal by its id (200 if it exists, 404 if it doesn't)
- `POST /api/animals`: creates an animal for the logged-in association; an `associationId` in the body is ignored (201 if created, 400 if the data is invalid)
- `PUT /api/animals/{id}`: replaces an animal's data; optional fields that are omitted are cleared (200 if updated, 400 if the data is invalid, 404 if the animal is not found)
- `PATCH /api/animals/{id}/status`: changes an animal's adoption status; setting it to `ADOPTED` also rejects its pending applications (200 if updated, 400 if the status is missing or invalid, 404 if the animal is not found)
- `DELETE /api/animals/{id}`: deletes an animal (204 if deleted, 404 if the animal is not found, 409 if the animal has adoption applications; mark it as adopted instead)
- `POST /api/animals/{animalId}/applications`: submits an adoption application for an animal (201 if submitted, 400 if the data is invalid, 404 if the animal is not found, 409 if the animal is not available for adoption, or if the same email already has a pending application for it)
- `GET /api/animals/{animalId}/applications?status=PENDING`: the animal's applications, newest first, with the applicants' contact details; `status` is optional (200, 404 if the animal is not found)
- `PATCH /api/applications/{id}/approve`: approves a pending application; the animal is marked as adopted and its other pending applications are rejected; `reviewedAt` records when (200 if approved, 404 if the application is not found, 409 if it is not pending)
- `PATCH /api/applications/{id}/reject`: rejects a pending application (200 if rejected, 404 if the application is not found, 409 if it is not pending)
- `GET /api/me/animals?page=0&size=20`: the logged-in association's animals, as a page like `GET /api/animals`
- `GET /api/me/applications?status=PENDING&page=0&size=20`: applications for all of the logged-in association's animals, newest first; `status` is optional
- `GET /api/auth/csrf`: sets the `__Host-XSRF-TOKEN` cookie (204)
- `POST /api/auth/login`: first login step, with `{"email", "password"}`; returns `{"id", "name", "email", "mustChangePassword", "totpSetUp", "nextStep"}` (200; 401 `Invalid email or password.`, whether or not the email exists)
- `POST /api/auth/totp`: second login step, with `{"code"}` from the authenticator app (204; 400 if the code is wrong, expired or already used)
- `POST /api/auth/totp/setup`: starts adding the account to an authenticator app; returns `{"secret", "otpauthUri"}` once (200; 409 if TOTP is already set up)
- `POST /api/auth/totp/setup/confirm`: finishes the setup with `{"code"}`, a first code from the app (204; 400 if the code is wrong)
- `GET /api/auth/me`: the logged-in association and its `nextStep` (200, 401 if not logged in)
- `POST /api/auth/password`: changes the password with `{"currentPassword", "newPassword"}` (204; 400 if the current password is wrong or the new one breaks a rule; 403 for a chosen password until the TOTP code was entered)
- `GET /api/auth/sessions`: the association's active sessions: when and from where (IP, browser) each logged in, when it was last used, and which is this one; `id` is a handle, not the session token
- `POST /api/auth/sessions/{id}/end`: ends another of its sessions, with `{"password"}` (204; 400 if the password is wrong; 404 if there's no such session; 409 for the current one: use logout)
- `POST /api/auth/sessions/end-others`: ends all its other sessions, with `{"password"}`; returns `{"ended"}` (200)
- `POST /api/auth/logout`: ends the session (204) and sends `Clear-Site-Data: "cache", "cookies", "storage"`, so the browser also drops the site's cookies, storage and cached responses

## Authorization
"Password only" is a session where the password was accepted but the TOTP code wasn't (yet); "Full login" has both.

| | Anonymous | Initial password | Password only | Full login, own data | Full login, another association's data |
|---|---|---|---|---|---|
| List and view animals | ✅ | ✅ | ✅ | ✅ | ✅ |
| Submit an application | ✅ | ✅ | ✅ | ✅ | ✅ |
| Create an animal | 401 | 403 | 403 | ✅ (always for its own association) | — |
| Edit, change status, delete an animal | 401 | 403 | 403 | ✅ | 403 |
| List an animal's applications (with applicants' contact details) | 401 | 403 | 403 | ✅ | 403 |
| Approve or reject an application | 401 | 403 | 403 | ✅ | 403 |
| `/api/me/animals`, `/api/me/applications` | 401 | 403 | 403 | ✅ (only its own) | — |
| `/api/auth/me`, `/api/auth/logout` | 401 (logout: 204) | ✅ | ✅ | ✅ | — |
| `/api/auth/password` | 401 | ✅ | 403 | ✅ | — |
| `/api/auth/totp` | 401 | 403 | ✅ | ✅ | — |
| `/api/auth/totp/setup`, `/setup/confirm` | 401 | 403 | ✅ (until TOTP is set up) | 409 | — |
| `/api/auth/sessions` (list, end) | 401 | 403 | 403 | ✅ (only its own) | 404 |

The association always comes from the login, never from the request. Applicants' contact details are only ever returned to the association that owns the animal (and to the applicant, in the response to their own submission). Every refusal (`403`) is logged with the account id.

## Authentication
- **Session:** `POST /api/auth/login` starts a server-side session, stored in PostgreSQL (Spring Session). The browser only gets the `__Host-SESSION` cookie (`Secure`, `HttpOnly`, `SameSite=Lax`, `Path=/`). A session ends after 30 minutes without requests, 12 hours after login however active it is, or at logout. Logging in and changing the password give the session a new id.
- **Several sessions:** an account can be logged in from up to 10 places at once; logging in an 11th time ends the least recently used session. `GET /api/auth/sessions` lists them, and the association can end any other one, or all others, after typing its password again. Changing the password ends every other session of the account.
- **CSRF:** call `GET /api/auth/csrf` and send the value of the `__Host-XSRF-TOKEN` cookie in the `X-XSRF-TOKEN` header with every `POST`, `PUT`, `PATCH` and `DELETE`, login and applications included. The token changes at login and logout; fetch it again after either.
- **Two-step login (TOTP):** the password alone gives no access to the association's data. Every account adds itself once to an authenticator app (Google Authenticator, Microsoft Authenticator, Aegis, 1Password...) and then sends the app's 6-digit code after the password at every login. Codes follow RFC 6238 (HMAC-SHA1, 30-second steps). A code is also accepted during the 30 seconds after it changes in the app, in case it changed while being typed, so it works for at most 60 seconds; and it works only once, even from two requests at the same moment. HMAC-SHA1 is the RFC's default and the only algorithm every authenticator app supports with a typed-in key; ASVS 5.0 lists it as "legacy", accepted here for that compatibility (as an HMAC with a 160-bit key it still gives more than 128 bits of security). Secrets are 160 random bits, stored encrypted with AES-256-GCM under the `TOTP_ENCRYPTION_KEY` key, so a copy of the database isn't enough to make codes. There are no recovery codes: a lost device goes through the operator's reset (see [Association accounts](#association-accounts)).
- **`nextStep`:** the login and `/me` answers say what's still needed: `CHANGE_PASSWORD` (initial password), `SET_UP_TOTP`, `ENTER_TOTP_CODE`, or `NONE`. Each step gives the session a new id.
- **First login:** an account with an operator-set initial password can only call `/me`, `/password` and `/logout` until it chooses its own password, then sets up TOTP. An expired initial password can't log in; the operator sets a new one.
- **Changing a chosen password** needs the TOTP code first, so a stolen password alone can't lock the owner out.
- **Logging:** logins, failed logins, accepted and refused TOTP codes, TOTP setups, password changes, sessions ended, logouts and refused requests (`403`) are logged with the account id and client IP, never the email, password, code or secret.

## Security documentation
The project targets OWASP ASVS 5.0 Level 2. The rules and decisions it asks to be written down are in [`docs/security/`](docs/security/README.md): every field's validation rule and every limit, what data is kept and for how long, the algorithms and secrets (with how to rotate them), who the app talks to, what's logged, and how quickly vulnerable dependencies are fixed.

**Data retention:** applications that have been approved or rejected are deleted 12 months after the decision, by a job that runs every day and whenever the app starts. Waiting applications stay until the association decides.

## Input rules
- Request bodies are limited to 64 KB.
- `description` (animal) and `message` (application): at most 2000 characters.
- `photoUrl`: an `https://` URL (at most 500 characters) or a bundled photo such as `/images/buddy.jpg` (`jpg`, `jpeg`, `png` or `webp`). Other schemes, including `http:`, `javascript:` and `data:`, are rejected.
- `applicantPhone` (optional): digits with optional single spaces, optionally starting with `+`, e.g. `+351 912 345 678`; at least 6 digits.
- Validation messages are always in English.

## Rate limits
Each client IP can make up to 120 API requests per minute, submit up to 10 adoption applications per hour and try to log in 10 times per 15 minutes (on top of the general limit). Each account also accepts at most 10 password attempts and 5 TOTP codes per 15 minutes, from any IP (with the password, 5 codes per 15 minutes leave about a 0.14% chance a day of guessing a code); accounts are never locked, the attempts just refill over time. Over a limit, the API answers `429 Too many requests` with a `Retry-After` header saying how many seconds to wait. Swagger UI and photos are not limited.

## Security headers
Every response carries `Strict-Transport-Security`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer` and a `Content-Security-Policy` that forbids scripts and framing (`default-src 'none'; frame-ancestors 'none'`). The web pages and Swagger UI get policies that only let them load their own files (the web pages: no inline scripts or styles, nothing from other sites). API responses (`/api/**`) also send `Cache-Control: no-store`; the web pages are revalidated on every visit, and their build files (`/assets/`, named by content hash) are cached for a year.

## Logging
Every response has an `X-Request-Id` header, and every log line written while handling that request carries the same id, so an error a client reports can be matched to its log lines. The id is always generated by the server; a value sent by the client is ignored. Each request ends with one log line: method, path (never the query string), status, duration and client IP. Validation failures, business-rule conflicts and rejected bodies are logged too, with field names only, never the submitted values; the database driver is configured to leave row values out of its error messages.

Behind Cloudflare and Render the client IP is read from `CF-Connecting-IP`, which Cloudflare always overwrites; `X-Forwarded-For` is never trusted. In production, `LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs` turns the logs into one JSON object per line.

## Error responses
All errors return the same JSON format, whatever the client's `Accept` header. Swagger UI lists the status codes of every endpoint.

```json
{
  "status": 400,
  "message": "Validation failed",
  "errors": {
    "name": "must not be blank"
  }
}
```

- `Validation failed`: one or more fields are invalid; `errors` lists each field and its message
- `Malformed JSON request`: the request body could not be read (invalid JSON or unknown enum value); `errors` is empty
- `Invalid request parameter`: a path or query parameter has the wrong type, e.g. `/api/animals/abc`; `errors` maps the parameter to the allowed values or the invalid value
- `<Resource> not found with id <id>` (404): a referenced resource does not exist, e.g. `"Association not found with id 999"`; `errors` is empty
- Business rule violation (409): the request conflicts with the current state of a resource, e.g. `"Animal with id 3 is not available for adoption."`; `errors` is empty
- Data conflict (409): the request would break the integrity of stored data; the message is always `"The request conflicts with existing data."`, without database details; `errors` is empty
- Concurrent update (409): another request changed the same animal or application at the same moment; the message is `"The resource was changed by another request. Please try again."`, and retrying is safe
- `Missing request parameter` (400): a required query parameter is missing; `errors` maps it to `"is required"`
- `Resource not found` (404): the URL doesn't match any endpoint; `errors` is empty
- `Method not allowed` (405): the endpoint exists but not for that HTTP method; the `Allow` header lists the supported ones
- `Unsupported media type` (415): the request body isn't JSON; `errors` says `"Content-Type": "must be application/json"`
- `Too many requests` (429): the client went over a rate limit; the `Retry-After` header says how many seconds to wait; `errors` is empty
- `Request body too large` (413): the request body is larger than 64 KB; `errors` is empty
- `An unexpected error occurred.` (500): something failed on the server (for example, the database is unreachable, which is reported after at most 5 seconds); no details are exposed, and the error is logged

## Association accounts
Associations log in with their email and a password. Accounts are created by the operator; there is no public sign-up and no demo login.

- **Passwords:** 15 to 64 characters, any characters, no rules about digits or symbols, and never forced to change periodically. Rejected: passwords from a list of about 11,000 common breached passwords (derived from [SecLists](https://github.com/danielmiessler/SecLists), MIT), and passwords containing words tied to the platform (`adoption`, `adopt`, `rescue`, `shelter`, `animal`, `association`, `platform`, `password`) or to the account's own name and email. Passwords are checked exactly as typed and stored as BCrypt hashes (cost 12).
- **Initial password / reset / lost device:** the operator runs `./gradlew resetPassword -Pemail=<association email>` (in Windows PowerShell, quote it: `"-Pemail=<association email>"`, or the email is split at its first dot) with `DB_URL`, `DB_USERNAME` and `DB_PASSWORD` pointing at the database. It shows the database and association it found, asks for the email again, and prints a random 24-character password once. That password expires after 24 hours and must be changed at the first login. The reset also removes the account's TOTP, so the association sets up its authenticator app again after changing the password. Send the password through a different channel than the association's email.
- **Ending sessions, disabling an account:** the operator runs, the same way as `resetPassword`:
  - `./gradlew endSessions -Pemail=<association email>` to log an association out everywhere, or `./gradlew endSessions -Pall=true` to log every association out (e.g. after a suspected leak);
  - `./gradlew disableAccount -Pemail=<association email>`: it can't log in any more, and its sessions end at once;
  - `./gradlew enableAccount -Pemail=<association email>`: undoes that (same password and TOTP as before).

  `resetPassword` also ends the association's sessions. Each tool asks for the email (or `all`) again before changing anything.
- **Before a reset of an existing account** (forgotten password or lost device), the operator confirms the request really comes from the association: call it back on the phone number on record (not one given in the request), and ask about something only the association knows, such as its animals or recent applications. A request that only arrives by email is not enough, since the email account may be what was lost or stolen.
- **Changing the password:** needs the current password; the new one must follow the rules above and differ from the current one.
- Emails are stored in lowercase, and login ignores case.

## Known limitations
- **No photo upload.** Associations can't add or change an animal's photo from the web pages yet; the API accepts an `https://` URL or a bundled `/images/` path, and the pages only show bundled ones.
- **Applicant emails aren't verified.** Anyone can submit an application with someone else's email address. The rate limit (10 applications per hour per IP) and the rule of one pending application per email and animal limit the abuse; a confirmation link can be added once the platform sends emails.

## MVP Scope

### Public users (no account)
- [x] Browse all animals (adopted ones are marked as adopted)
- [x] View an animal's profile (name, species, age, description, photo...)
- [x] Submit an adoption application

### Rescue associations (authenticated)
- [x] Log in (web pages: password, first-login password change, authenticator setup, code; sessions and logout)
- [x] Add, edit and remove animals (photos: not yet; see Known limitations)
- [x] Mark an animal as adopted
- [x] Review adoption applications (approve / reject)

## Out of Scope (for now)
- Association self-registration (accounts created manually)
- Image upload (photo URL only)
- Search and filters
- Email notifications
- Adopter accounts
 
## Tech Stack
- Backend: Java, Spring Boot, Spring Data JPA, Spring Security, Spring Session, Flyway
- Database: PostgreSQL
- Frontend: React, TypeScript, React Router, Vite (tests: Vitest, Testing Library)
- Tooling: Docker, Gradle
- Hosting: Render (API and web pages in one Docker image) + Neon (PostgreSQL)

## Milestones
1. Animal CRUD + PostgreSQL + first deploy (done)
2. Associations + adoption applications (business rules + unit tests) (done)
3. Association login (Spring Security) + protected endpoints: login with TOTP, sessions and session management, CSRF, ownership (done)
4. React: animal list + profile + application form, connected to the API (public pages done; next: the associations' area: login with TOTP, their animals and applications, sessions)
5. README polish, screenshots

## Definition of Done
- All MVP features work end-to-end
- Live at a public URL
- Unit tests for the adoption application service
- README with setup instructions and screenshots