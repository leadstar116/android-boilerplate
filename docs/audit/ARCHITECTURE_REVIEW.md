# Architecture review

The Android project contains 5 Activities, a shared Activity base, one RecyclerView adapter, 3 model classes, repositories for catalog/auth/screens, a SQLite category store, encrypted session preferences, and one HTTP client. The server contains Express routes in `server/src/app.js`, SQLite schema/seed in `db.js`, authentication in `auth.js`, and bootstrap in `index.js`. This is a manageable starter, but several patterns will become expensive at 50–100 screens.

## Separation and scaling

| Area | Evidence | Finding / priority | Recommended direction |
|---|---|---|---|
| View vs data | Activities call repositories; SQL stays in stores/API. | Good baseline, but `CatalogActivity` owns filtering, pagination state, category sync, request generations and UI creation. **P2** | Add screen state/presenter classes and shared loading/error state components. |
| UI composition | `AppActivity` creates buttons/text; each Activity assembles layouts imperatively. | Repeated spacing and state rendering will multiply across 50 screens. **P1** | Tokenized native components/layout factories and a screen shell with navigation/state slots. |
| Remote pages | `RemoteActivity` is one renderer for all pages. | Extends content cheaply within four block types, but 30-page cap and full `LinearLayout` inflate all blocks. **P2** | Typed component registry and RecyclerView for complex pages; schema capability negotiation. |
| Dependencies | One `ShopApplication` owns singleton repositories and bounded executor. | Small and understandable; public mutable fields couple callers to implementation. **P2** | Constructor injection/interfaces at feature boundaries, scoped service graph. |
| Networking | `ApiClient` does raw `HttpURLConnection`, JSON, errors and path checks. | Central transport, but no shared typed contract, retry policy, telemetry or authenticated request interception. **P2** | Typed response/error models, contract tests, centralized 401 handling, bounded retry. |
| Lifecycle | `TaskScope` cancels Futures on destroy; catalog generation discards stale replies. | Helpful, but interruption may not promptly abort blocking `HttpURLConnection`; `TaskScope` callback rejection runs on caller thread and `get()` cancellation races need testing. **P2** | Explicit connection disconnect/cancellation; lifecycle stress tests. |
| Persistence | `CategoryStore` version 1; `onUpgrade` throws. | Any future schema upgrade fails. **P1** | Numbered, transactional migrations with upgrade tests and backup policy. |
| Config | Debug API URL is emulator-local; release URL is `shop.example.invalid`. | Correctly separates debug cleartext from release HTTPS, but release unusable until configured. **P1** | Environment-specific signed build config and deployment checks. |
| API contract | Product `priceCents` is integer USD, errors use `{error}`; client models parse JSON. | No formal contract or generated validation. Search matches both title and category under one `q`. **P2** | OpenAPI/JSON schema and cross-platform contract tests. |
| Backend layout | All routes in one `app.js`; synchronous better-sqlite3 reads/writes. | Fine at demo scale, but route/service/data layers and pagination/search indexes will matter at load. **P2** | Separate route modules and services when behavior grows; profile before scaling. |
| Auth | scrypt, opaque hashed sessions, IP rate limit. | In-memory limit and single SQLite writer limit multi-instance deployment; proxy/TLS setup not present. **P1** | Shared abuse controls, staging TLS/proxy tests, session cleanup job and recovery flow. |
| Naming/dependencies | Names largely consistent; direct Android platform APIs and few libraries. | No obvious unnecessary runtime dependency; custom HTTP/UI infrastructure incurs maintenance. **P3** | Standardize naming and evaluate supported libraries only after measurement. |
| Errors | API central 500 handler; client generic Toast/retry text. | Server logs message only; malformed screen file yields 500. Client error types collapse offline/timeout/server errors. **P2** | Structured logging and a UI error taxonomy. |

## Remote screen architecture proposal

Use a signed app containing a fixed **capability registry** of safe native components and actions. Each manifest declares schema version, minimum client capability set, revision, stable page IDs and typed component properties. The server selects a compatible manifest by app capability/version, validates it before publication, stores immutable revisions, and atomically switches the active revision. The app validates the whole response, verifies references and limits, stores the last two known-good revisions transactionally, and falls back if the current one fails. ETags reduce transfer; they do not establish authenticity. HTTPS and protected publishing are required. Existing components may render new logical screens; adding Java classes, permissions or new native behavior remains an APK release. No downloaded executable code is needed.

## 50/100-screen assessment

**50 remote editorial pages:** feasible only if they fit the four current blocks after increasing the 30-page cap; visual quality and navigation discovery would be poor. **50 native feature screens:** current Activity-by-Activity programmatic layouts and request state would create substantial duplication. **100+ screens:** route ownership, analytics, accessibility, design tokens, migration and API contracts need explicit module boundaries. The next architecture step is reusable screen shells and state handling, then a versioned component registry and contract tests. Avoid a broad rewrite until device behavior is measured.
