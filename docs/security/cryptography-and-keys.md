# Cryptography and keys

## Cryptographic inventory (V11.1.2)

| Use | Algorithm | Where | Notes |
|---|---|---|---|
| Association passwords | BCrypt, cost 12 | `PasswordHashing` | Stored with a `{bcrypt}` prefix (`DelegatingPasswordEncoder`), so a future algorithm can be added and old hashes upgraded at login. Passwords are limited to 72 bytes, the most BCrypt reads |
| TOTP codes | HMAC-SHA1, 6 digits, 30-second steps (RFC 6238) | `Totp` | SHA-1 is kept on purpose: it's the only algorithm every authenticator app supports. ASVS allows it for HOTP/TOTP; a code is accepted in its step and the previous one (at most 60 seconds) and only once |
| TOTP secrets at rest | AES-256-GCM, 12-byte random nonce, 128-bit tag; the association's id as associated data | `TotpSecretCipher` | A secret can't be read without the key or copied to another account's row |
| TOTP secrets | 160 random bits | `Totp` (`SecureRandom`) | The size RFC 4226 recommends |
| Session ids | 216 random bits, Base64url | `SecureSessionIdGenerator` (`SecureRandom`) | Travels only in an `HttpOnly`, `Secure`, `__Host-` cookie; never logged |
| CSRF tokens | Random (Spring Security's `CsrfTokenRepository`), changed at login and logout | `SecurityConfig` | In the `__Host-XSRF-TOKEN` cookie and the `X-XSRF-TOKEN` header |
| Initial passwords | 24 characters from a 57-character alphabet (about 140 bits) | `InitialPasswords` (`SecureRandom`) | Shown once to the operator; valid 24 hours; must be changed at first login |
| HTTPS | TLS, managed by Render (certificates and cipher suites) | Platform | HSTS sent by the app on every answer |
| Database connection | TLS to Neon | `DB_URL` | Certificate checking (`sslmode=verify-full`) is tracked as ASVS V12.3.2 |

No custom cryptography: everything comes from the JDK (`javax.crypto`, `SecureRandom`) and Spring Security.

## Secrets and keys (V11.1.1, V13.3.1)

| Secret | Where it lives | Who can reach it | Rotation |
|---|---|---|---|
| Database password (`DB_PASSWORD`, with `DB_URL` and `DB_USERNAME`) | Render environment variables; Neon | The developer (Render and Neon accounts) | Below |
| `TOTP_ENCRYPTION_KEY` (32 random bytes, Base64) | Render environment variable; a copy in the developer's password manager | The developer | Below |
| Association passwords and TOTP secrets | Database, as BCrypt hashes and AES-GCM ciphertext | Nobody can read the values | The association changes its password; the operator resets password and TOTP (`./gradlew resetPassword`) |
| Initial passwords | Shown once to the operator, sent to the association by another channel than its email | The operator, for at most 24 hours | Expire by themselves |
| Local development values | `.env` on the developer's machine (ignored by git); `.env.example` has no values | The developer | Any time |

**Why Render's environment variables are enough (V13.3.1).** A dedicated secrets manager (a vault) would add a service to run and secure for two secrets. Render stores environment variables encrypted and shows them only to the workspace's members, which is only the developer. The Render, Neon and GitHub accounts all use two-factor authentication (confirmed 2026-12-15). Secrets never go into the code, the repository, the Docker image, logs or chat.

**Rules for every secret:** generated with a secure random source (`openssl rand -base64 32` or the platform), never reused between local and production, never printed by the app (a missing or wrong `TOTP_ENCRYPTION_KEY` stops the app with a message that doesn't contain it).

### Rotating the database password

When: if it may have leaked, when someone loses access, or once a year.

1. In Neon, reset the role's password (or create a new role with the same rights).
2. In Render, set the new `DB_PASSWORD` (and `DB_USERNAME` for a new role); Render redeploys.
3. Check the app is up (`GET /api/animals` answers `200`), then remove the old role if one was created.

### Rotating `TOTP_ENCRYPTION_KEY`

When: only if it may have leaked. The app reads one key, so the existing secrets can't be decrypted with a new one; rotating means every association sets up its authenticator app again.

1. Generate a new key and keep a copy in the password manager.
2. Set it in Render; Render redeploys.
3. For each association, run `./gradlew resetPassword -Pemail=…` against production: it sets a new initial password and removes the TOTP secret. Send each new password through another channel than the email.
4. Each association logs in, chooses a password and adds the account to its app again.

If associations become many, a re-encryption tool (decrypt with the old key, encrypt with the new one) replaces step 3.
