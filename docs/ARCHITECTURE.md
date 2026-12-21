# Architecture and contracts

## Repository – Model – View

```text
View (Activity + RecyclerView adapter)
    ↓ user action; async lifecycle scope
Repository (Catalog / Auth / Screens)
    ↓ explicit JSON API models and data access
Model / persistence (immutable Category, Product, ProductPage; SQLite; Keystore)
    ↓
ApiClient (timeouts, bounded response, no redirects)
    ↓
Express API → better-sqlite3 + prepared SQL
```

Views do not execute SQL or construct REST requests. ShopApplication owns single repository instances, one category DB, and bounded background I/O (3 core, maximum 4 threads, bounded queue). Activities cancel pending work on destruction; filter generations discard stale search responses. Android UI changes happen on the main thread. List rows reuse RecyclerView holders, load downsampled Glide requests, and clear recycled requests. No static Activity references are held by repositories.

ThemePreferences is the source of truth for the accent color. AppActivity renders reusable themed buttons, correct foreground contrast, and shared spacing. Existing activities recreate when resumed after a change. Local preferences are preserved across app restarts. Native styles provide neutral surfaces and status bars.

## Category synchronization

1. Android reads local SQLite rows and displays them immediately after the background query.
2. Request GET /api/v1/categories?hash=local_snapshot_hash.
3. Server orders by sort_order/id; each record contains a SHA-256 of JSON([id,title,sortOrder]). Snapshot hash is SHA-256 of JSON([record hashes]).
4. If the snapshot hash matches, the response contains unchanged=true and no category records.
5. Otherwise client compares per-record hashes, writes only new/changed rows and deletes missing IDs in one transaction. Snapshot hash updates in the same transaction, after successful operations.
6. If network/API fails, local data remains unchanged. User can retry.

The server's returned hash is an equality/change detection field, not a digital signature. TLS protects transport in release. Replace image filenames when image content changes for reliable Glide invalidation.

## API v1

| Method | Endpoint | Contract |
|---|---|---|
| GET | /health | status, apiVersion |
| GET | /categories?hash=... | hash, unchanged, categories if changed |
| GET | /products?limit=20&q=...&categoryId=...&cursor=... | items, nextCursor (null ends list); limit 1–50 |
| GET | /products/:id | full product model |
| GET | /screens | schemaVersion, revision, pages; ETag / If-None-Match |
| POST | /auth/register | email/password JSON; session + user; 201 |
| POST | /auth/login | email/password JSON; session + user |
| GET | /auth/me | Bearer token → user |
| POST | /auth/logout | Valid-format Bearer token → idempotent 204 for first, repeated, expired or unknown token; malformed/missing → 401; DB failure → 500 |

All endpoints above are under /api/v1. Product list is public; account endpoints use bearer tokens. Error shape is {"error":"message"}. Category ID and cursor are positive integers represented as query strings; nextCursor is the last returned product ID. Prices are integer USD cents. Inputs are bound with prepared statements, including literal title/category substring search. The API sends at most 50 products per call. SQLite indexes support stable cursor ordering and category filtering. For a very large catalog, consider indexed FTS search, query plans, real load testing, and a separately indexed search service when warranted.

## Remote screen schema 1

- Maximum serialized client payload 65,536 characters, server file limit 65,536 bytes; max 30 pages, 40 blocks/page.
- Screen IDs: lowercase identifier beginning with a letter, max 64 chars. Page IDs unique. Links must resolve to pages in the same manifest.
- Allowed blocks: heading (160 chars), text (2000 chars), image (same-origin /images/ allowlist; no traversal), button (80 chars). Unknown block/action or unsupported schema invalidates the complete new manifest.
- Allowed actions: screen, catalog, product, settings, account. No arbitrary URLs, intents, scripts, executable downloads or permission updates.
- ETag represents exact serialized server payload. Client atomically replaces cached manifest and ETag only after validation. On 304, reuse validated cached manifest. On invalid/unreachable API, keep the previous compatible manifest. On initial failure, show retry UI.
- Schema version changes require shipping a compatible renderer first; keep old schema endpoint available for older clients. Maintain config history and publish atomically using temp-file rename. Treat manifest editing as a privileged deployment operation.
- No runtime DEX/JAR, JavaScript bridge, plugin loader, reflection-based executable updates. New native behavior requires normal signed APK delivery. Google Play policy context: https://support.google.com/googleplay/android-developer/answer/16559646.

## Authentication and storage

- Register and login accept normalized email and 8–128-character passwords. scrypt with random salts, constant-time comparison, generic login failure; duplicate registration returns conflict.
- Random 256-bit opaque server session token; only SHA-256 token hash stored in SQLite. Server validates expiry for each authenticated call, with 7-day expiry and revocation on logout. Expired sessions are cleaned during authentication issuance.
- A single versioned authentication ledger contains the optional session and bounded pending revocations. Android Keystore AES-GCM encrypts the entire record, and AtomicFile commits it as one unit; backup is disabled. The old encrypted preference migrates with the existing key. Local logout atomically removes the active session and queues its token before any remote request. The app retries pending idempotent revocations after launch and on Account entry. A failed remote request leaves the token pending; explicit reset warns that any unresolved server session can last until its seven-day expiry. Saved accounts are unverified until `/auth/me` validates the same user ID and email.
- Auth rate-limit defaults to 20 attempts per IP per 15 minutes. Production should use a reverse proxy with HTTPS and carefully configured trusted-proxy/rate-limit settings, persistent/distributed abuse controls, account verification and recovery.

## Extending

Add models for data contracts, a Repository for data access, and an Activity or declarative block for a new feature. Keep asynchronous Repository calls in bounded TaskScope and never hold Activity context in a singleton. Use SQLite migrations for schema changes rather than destructive replacement. The starter uses fixed USD formatting and English display text; localize strings as needed. Add full accessibility, screen rotation, API-24, memory/scroll, slow network, and release signing verification before production.
