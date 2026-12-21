# API v1 authentication contract (Phase 2B.4)

All routes use `/api/v1/auth` and send `Cache-Control: no-store`. Register returns 201 and login returns 200 with `{token, expiresAt, user:{id,email}}`. The bearer token is a random 32-byte base64url value (43 characters); only its SHA-256 hash is stored in SQLite. Session TTL is seven days. Credentials, rate limiting, password hashing and existing 400/401/409/429 responses are unchanged.

`GET /me` requires `Authorization: Bearer <token>`. Missing, malformed, unknown, revoked or expired tokens return 401. A valid token returns `{user:{id,email}}` for that token's user only.

`POST /logout` requires the same header syntax and has no request body. The server hashes the token and deletes only the matching session row. It returns an empty 204 if that row was deleted or was already absent, expired or unknown. This is deliberately idempotent so a client can retry after a lost response. Missing or malformed authorization returns 401. A SQLite failure returns 500; it is never treated as successful revocation. Logout status does not reveal whether the token existed. Other sessions, including those for the same user, remain valid.

The Android transport sends one POST per call. It does not automatically replay login, registration or logout after an ambiguous network failure. The authentication repository performs a separate logical logout retry from its encrypted pending ledger. It removes an entry only after confirmed 204; an uncertain result remains pending. A client cannot revoke a newly issued token if its login response was entirely lost before the token was known, so server expiry is the final bound in that case.
