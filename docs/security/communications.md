# Communications

## Who talks to whom (V13.1.1)

```
Browser ──HTTPS──▶ Cloudflare ──▶ Render (the app: API + web pages) ──TLS──▶ Neon (PostgreSQL)
```

| From | To | Protocol | What for |
|---|---|---|---|
| Browsers (visitors, associations) | The app, `adoption-platform-2vli.onrender.com` | HTTPS only (HSTS) | Web pages, their files, the API. One origin: the pages call the API on the same host |
| Render's edge (Cloudflare) | The app | HTTP inside Render's network | Render ends TLS and passes the request on, with the client IP in `CF-Connecting-IP` |
| The app | Neon (`DB_URL`) | PostgreSQL over TLS, port 5432 | All stored data, sessions included |
| The developer | GitHub, Render, Neon | HTTPS | Code, deploys, database administration |
| The operator tools (`./gradlew resetPassword`, `endSessions`, …) | Neon | PostgreSQL over TLS | Account administration, run from the developer's machine |

There is nothing else: no email, no third-party APIs, no webhooks, no analytics, no fonts or scripts from other sites. Builds download dependencies from Maven Central, npm and Docker Hub, but the running app doesn't.

## Allowlist of external systems (V13.2.4, V13.2.5)

The running app may connect to **one** external system: **the Neon database** named in `DB_URL`. It makes no other outbound connection: no code builds a URL from user input or fetches one (photos are links the browser loads, and the web pages only show the app's own `/images/`). The Content-Security-Policy of the web pages (`connect-src 'self'`, `img-src 'self'`, `script-src 'self'`, `font-src 'self'`) keeps the browser to the same allowlist: the app itself.

If a feature ever needs an outbound call (sending email, for example), it gets a fixed host in configuration, never one from a request, and this page is updated first.

## HTTP to HTTPS (V4.1.2)

ASVS asks APIs not to redirect `http://` to `https://` silently, because a client that sent a session cookie or credentials over HTTP already leaked them. Here, Render's edge answers every `http://` request with a `301` to `https://` before it reaches the app, and that can't be turned off on Render. Accepted, because:

- The session and CSRF cookies are `Secure` and `__Host-`: a browser never sends them over HTTP.
- Every answer carries `Strict-Transport-Security`, so a browser that has visited once never makes an HTTP request again.
- The web pages call the API with relative URLs on the same HTTPS origin; nothing in the app, its docs or the README links to `http://`.
- The remaining risk is a client that deliberately sends a login `POST` to `http://`: its body would cross the network in the clear before the redirect. Browsers using the web pages can't do that (HSTS and same-origin HTTPS), and the README and API docs only show `https://` addresses. A login sent that way would still fail, because it lacks the CSRF cookie, which only exists over HTTPS.

## API documentation endpoints (V13.4.5)

Swagger UI (`/swagger-ui.html`) and the OpenAPI document (`/v3/api-docs`) are public on purpose: the project is a portfolio, and the API is meant to be read. They describe only what the API already exposes to anyone who calls it: endpoints, fields, rules and error formats. They contain no secrets, internal hostnames or example data from the database. Protected endpoints still answer `401` without a session, whatever the docs say.

There are no monitoring or management endpoints: Spring Boot Actuator is not included, and `/actuator` answers `401` like any other path that isn't public.
