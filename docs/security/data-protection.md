# Data protection

## What the platform keeps (V14.1.1)

| Data | Where | Class | Why it's kept |
|---|---|---|---|
| Applicant's name, email, phone, message | `adoption_application` | **Personal** (about people who didn't create an account) | So the association can contact the applicant and decide |
| Association's name, email, phone, address, description | `association` | Organisation contact details (personal when they name a person) | Shown with its animals; the email is also the login |
| Association's password hash | `association.password_hash` | **Secret** | Login (BCrypt; the password itself is never stored) |
| Association's TOTP secret | `association.totp_secret_encrypted` | **Secret** | Second login step (encrypted with AES-256-GCM) |
| Initial password expiry, TOTP state | `association` | Internal | Login steps |
| Sessions: id, account, login time, last use, client IP, browser | `spring_session*` | **Personal** (IP) and **secret** (session id) | Keeping the association logged in, and its list of sessions |
| Animals | `animal` | Public | Shown to everyone |
| Logs | Render (see [Logging](logging.md)) | Contains client IPs and account ids | Security monitoring and debugging |

Nothing else is collected: no analytics, no tracking cookies, no third-party scripts, nothing in the browser's storage. The only cookies are the session cookie and the CSRF token.

## Protection per class (V14.1.2)

| Class | Who can see it | How it's protected | Kept for |
|---|---|---|---|
| Applicant data | The association that owns the animal (in its area and through its API calls); the operator through the database | Ownership checks (`403` for anyone else); never in logs (field names only); `Cache-Control: no-store` on API answers; TLS everywhere | **Until decided, then 12 months after the decision**; deleted automatically (below) |
| Association contact details | Name: everyone (with its animals). The rest: the operator | Not exposed by the API beyond the name | While the account exists |
| Secrets (password hash, TOTP secret, session ids) | Nobody through the API; the operator can see hashes and ciphertexts in the database, never the values | BCrypt; AES-256-GCM with a key outside the database; session ids only in an `HttpOnly`, `Secure`, `__Host-` cookie | Password and TOTP: while the account exists (reset by the operator). Sessions: until logout or timeout (30 minutes idle, 12 hours at most), then deleted by Spring Session |
| Session metadata (IP, browser) | The account itself (its sessions list) and the operator | As sessions | As sessions |
| Logs | The developer (Render account with 2FA) | Never contain passwords, codes, secrets, emails, names or submitted values | 7 days (Render's retention) |
| Database backups | The developer (Neon account with 2FA) | Neon's encryption at rest | Neon's history window: 6 hours on the Free plan |

**Deletion on request.** An applicant can ask the association or the operator to delete their application before the 12 months end; the operator deletes it in the database (`DELETE FROM adoption_application WHERE id = …`, after checking it's the right one) and confirms by email. An association that leaves: the operator disables the account (`./gradlew disableAccount`), then deletes its animals, applications and account.

## The controls, as implemented (V14.2.4)

| Rule above | Implemented by | Checked by |
|---|---|---|
| Only the owning association sees applications | `Ownership`, `MyAssociationController`, service checks | `SecurityRulesTest`, `AdoptionApplicationControllerTest`, `MyAssociationControllerTest` |
| Decided applications deleted after 12 months | `ApplicationRetention`: daily at 03:15 UTC and at every start (the free Render service sleeps when idle) | `ApplicationRetentionTest`; the query runs at startup in `AdoptionPlatformApplicationTests` |
| No personal data in logs | Log statements use ids and field names only; the JDBC driver leaves row values out of errors | `RequestLoggingFilterTest`, `GlobalExceptionHandlerTest`; [Logging](logging.md) lists every log line |
| API answers not cached | `SecurityHeadersFilter` (`no-store` on `/api/**`) | `SecurityHeadersFilterTest` |
| Nothing kept in the browser | Web pages keep data in memory only; logout sends `Clear-Site-Data` | `association.test.tsx`, `AuthControllerTest` |
| Secrets stored only as hashes or ciphertext | `PasswordHashing`, `TotpSecretCipher` | `PasswordHashingTest`, `TotpSecretCipherTest` |

A deleted application can still be in Neon's history for up to its history window (6 hours on the Free plan), and nowhere else: logs never contain it.
