# Animal Adoption Platform

A web platform that connects animal rescue associations with people looking to adopt.

**Live demo:** https://adoption-platform-2vli.onrender.com/api/animals

**API docs (Swagger UI):** https://adoption-platform-2vli.onrender.com/swagger-ui.html

> Hosted on a free tier: the first request after a period of inactivity may take up to a minute.

## How to run locally
- Prerequisites: Java 21, Docker
- Copy `.env.example` to `.env`
- Run `docker compose up -d`
- Run `./gradlew bootRun`
- Open `http://localhost:8080/api/animals`

## API endpoints
- `GET /api/animals`: returns all animals
- `GET /api/animals/{id}`: returns a single animal by its id (200 if it exists, 404 if it doesn't)
- `POST /api/animals`: creates an animal for an association (201 if created, 400 if the data is invalid, 404 if the association is not found)
- `PUT /api/animals/{id}`: replaces an animal's data; optional fields that are omitted are cleared (200 if updated, 400 if the data is invalid, 404 if the animal is not found)
- `PATCH /api/animals/{id}/status`: changes an animal's adoption status; setting it to `ADOPTED` also rejects its pending applications (200 if updated, 400 if the status is missing or invalid, 404 if the animal is not found)
- `DELETE /api/animals/{id}`: deletes an animal (204 if deleted, 404 if the animal is not found, 409 if the animal has adoption applications; mark it as adopted instead)
- `POST /api/animals/{animalId}/applications`: submits an adoption application for an animal (201 if submitted, 400 if the data is invalid, 404 if the animal is not found, 409 if the animal is not available for adoption, or if the same email already has a pending application for it)
- `PATCH /api/applications/{id}/approve`: approves a pending application; the animal is marked as adopted and its other pending applications are rejected; `reviewedAt` records when (200 if approved, 404 if the application is not found, 409 if it is not pending)
- `PATCH /api/applications/{id}/reject`: rejects a pending application (200 if rejected, 404 if the application is not found, 409 if it is not pending)

## Input rules
- Request bodies are limited to 64 KB.
- `description` (animal) and `message` (application): at most 2000 characters.
- `photoUrl`: an `https://` URL (at most 500 characters) or a bundled photo such as `/images/buddy.jpg` (`jpg`, `jpeg`, `png` or `webp`). Other schemes, including `http:`, `javascript:` and `data:`, are rejected.
- `applicantPhone` (optional): digits with optional single spaces, optionally starting with `+`, e.g. `+351 912 345 678`; at least 6 digits.
- Validation messages are always in English.

## Security headers
Every response carries `Strict-Transport-Security`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer` and a `Content-Security-Policy` that forbids scripts and framing (`default-src 'none'; frame-ancestors 'none'`). Swagger UI gets a policy that only lets it load its own files. API responses (`/api/**`) also send `Cache-Control: no-store`.

## Error responses
All errors return the same JSON format, whatever the client's `Accept` header:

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
- `Request body too large` (413): the request body is larger than 64 KB; `errors` is empty
- `An unexpected error occurred.` (500): something failed on the server (for example, the database is unreachable); no details are exposed, and the error is logged

## MVP Scope

### Public users (no account)
- [ ] Browse all animals (adopted ones are marked as adopted)
- [ ] View an animal's profile (name, species, age, description, photo...)
- [ ] Submit an adoption application

### Rescue associations (authenticated)
- [ ] Log in
- [ ] Add, edit and remove animals
- [ ] Mark an animal as adopted
- [ ] Review adoption applications (approve / reject)

## Out of Scope (for now)
- Association self-registration (accounts created manually)
- Image upload (photo URL only)
- Search and filters
- Email notifications
- Adopter accounts
 
## Tech Stack
- Backend: Java, Spring Boot, Spring Data JPA, Spring Security (planned), Flyway
- Database: PostgreSQL
- Frontend: React (planned)
- Tooling: Docker, Gradle
- Hosting: Render (app, via Docker) + Neon (PostgreSQL)

## Milestones
1. Animal CRUD + PostgreSQL + first deploy (done)
2. Associations + adoption applications (business rules + unit tests) (done; listing an animal's applications returns with association login in milestone 3)
3. Association login (Spring Security) + protected endpoints
4. React: animal list + profile + application form, connected to the API
5. README polish, screenshots

## Definition of Done
- All MVP features work end-to-end
- Live at a public URL
- Unit tests for the adoption application service
- README with setup instructions and screenshots