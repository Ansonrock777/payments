# Storing secrets: hash it or lock it?

If you only need to **check** a secret, store a hash. If you need to **use** it again, lock
(encrypt) it.

**Example:** User 1's shop sends its API key. We hash what came in and compare: we never need the key
itself. But to sign a webhook we need the real signing secret, so that one is locked with a key from
`.env`.

| Secret | Stored as | Why |
|---|---|---|
| Shop's API key | SHA-256 hash | Only checked. If the database leaks, the keys do not |
| Webhook signing secret | AES-GCM | Used to sign, so we must read it back |
| Staff password | BCrypt hash, in memory | People choose passwords, so guessing must be slow |

**Why is the API key not hashed with BCrypt too?** BCrypt is slow on purpose, to stop guessing. A
random 32-byte key cannot be guessed, so the slowness would only slow down every request.

**What GCM adds:** if anyone changes the stored bytes, opening them fails instead of giving rubbish.

## Where

- Code: `Crypto.sha256Hex`, `SecretBox`, `MerchantService`
- Proved by: `MerchantApiTest`, `SecretBoxTest`
