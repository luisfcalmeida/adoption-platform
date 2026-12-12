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
- `DELETE /api/animals/{id}`: deletes an animal (204 if deleted, 404 if the animal is not found)
- `POST /api/animals/{animalId}/applications`: submits an adoption application for an animal (201 if submitted, 400 if the data is invalid, 404 if the animal is not found, 409 if the animal is not available for adoption)
- `GET /api/animals/{animalId}/applications`: lists an animal's adoption applications, newest first; optional `?status=PENDING|APPROVED|REJECTED` filter (200, also when the list is empty; 400 if the status is invalid, 404 if the animal is not found)
- `PATCH /api/applications/{id}/approve`: approves a pending application; the animal is marked as adopted and its other pending applications are rejected (200 if approved, 404 if the application is not found, 409 if it is not pending)
- `PATCH /api/applications/{id}/reject`: rejects a pending application (200 if rejected, 404 if the application is not found, 409 if it is not pending)

## Error responses
All errors return the same format:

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
- `Invalid request parameter`: a path or query parameter has the wrong type, e.g. `?status=BANANA` or `/api/animals/abc`; `errors` maps the parameter to the allowed values or the invalid value
- `<Resource> not found with id <id>` (404): a referenced resource does not exist, e.g. `"Association not found with id 999"`; `errors` is empty
- Business rule violation (409): the request conflicts with the current state of a resource, e.g. `"Animal with id 3 is not available for adoption."`; `errors` is empty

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
2. Associations + adoption applications (business rules + unit tests) (in progress: business rules and unit tests done, listing applications in review)
3. Association login (Spring Security) + protected endpoints
4. React: animal list + profile + application form, connected to the API
5. README polish, screenshots

## Definition of Done
- All MVP features work end-to-end
- Live at a public URL
- Unit tests for the adoption application service
- README with setup instructions and screenshots