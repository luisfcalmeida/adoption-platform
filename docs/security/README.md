# Security documentation

The project targets [OWASP ASVS 5.0](https://github.com/OWASP/ASVS) Level 2. These pages record the rules and decisions that ASVS asks to be written down; the code and its tests are the rest of the evidence.

| Page | What it covers | ASVS |
|---|---|---|
| [Input validation and limits](input-validation.md) | Every field's rules, rules between fields, business and rate limits, expensive operations | V2.1.1, V2.1.2, V2.1.3, V2.2.3, V15.1.3 |
| [Data protection](data-protection.md) | What data is kept, how sensitive it is, who sees it, how long it's kept | V14.1.1, V14.1.2, V14.2.4 |
| [Cryptography and keys](cryptography-and-keys.md) | Algorithms in use, every secret and key: where it lives, who can reach it, how it's rotated | V11.1.1, V11.1.2, V13.3.1 |
| [Communications](communications.md) | Who talks to whom, the allowlist of external systems, HTTP to HTTPS, public API docs | V4.1.2, V13.1.1, V13.2.4, V13.2.5, V13.4.5 |
| [Logging](logging.md) | What's logged and what never is, where logs go, how long they're kept, who reads them | V16.1.1, V16.2.3 |
| [Dependencies](dependencies.md) | Time frames to fix vulnerable components, and how they're found | V15.1.1 |

Keep them true: a change to a rule, a limit, a log line or a secret updates the page in the same pull request.
