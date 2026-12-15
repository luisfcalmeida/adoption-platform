# Dependencies

## Time frames to fix vulnerable components (V15.1.1)

Counted from the day a fixed version is published (or, with no fix, from the day the advisory is published):

| Severity (CVSS / advisory) | Fixed within |
|---|---|
| Critical or high | **7 days** |
| Medium or low | **30 days** |

Fixing means: updating to a fixed version, or, when there's none, removing or replacing the component, or writing down why the vulnerable code can't be reached here (in the pull request that closes the alert). The same time frames apply to the Docker base images.

Ordinary updates without a known vulnerability are done at least once a month, so falling behind never makes an urgent fix a big upgrade.

## What's covered

| Part | Pinned in | How vulnerabilities are found |
|---|---|---|
| Java libraries | `build.gradle` (Spring Boot's managed versions) | GitHub Dependabot alerts (tracked as ASVS V15.2.1) |
| npm packages (web pages) | `frontend/package.json` (exact versions) and `package-lock.json`, installed with `npm ci` | `npm audit` before each frontend change; Dependabot |
| Docker base images (`node`, `eclipse-temurin`) | `Dockerfile` | Dependabot; pinning by digest is tracked as P-INF-3 |
| Gradle wrapper | `gradle/wrapper` | Wrapper validation in CI (P-INF-2) |

A list of every component (SBOM) is tracked as ASVS V15.1.2.
