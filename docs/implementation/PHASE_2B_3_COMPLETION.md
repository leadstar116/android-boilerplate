# Phase 2B.3 — networking, cancellation and resilience

**Base:** independently audited Phase 2B.2-R `709443237acc7fc23889ee76373a0ce6e3b711aa`. The supplied audit identified one obsolete assertion in `CategoryStoreMigrationTest`; the supplied patch was applied verbatim as a separate test-only commit, `4e728ab`, before this phase. It checks that invalid local rows are absent from `store.list()` while their raw SQLite record remains after a failed refresh. The audit's host SQLite simulation passed 8/8 with that correction, but no Android device tests were executed. This phase does not alter category hashes, SQLite migrations, API v1 routes/fields, Glide, Java/API 24 minimum, Node/Express/SQLite, theme preferences or the UI design.

## Implementation

`ApiClient` retains `HttpURLConnection` and its existing `get` and `request` entry points. It has injectable connection factory, monotonic and wall clocks, waiter, jitter and scheduler for deterministic tests. `NetworkFailure.Kind` distinguishes cancellation, evidenced offline/DNS/connectivity failure, timeout, TLS, HTTP and 429 rate limiting, protocol, body limit, queue rejection and generic transport failure. HTTP status remains available through `ApiException.status`, preserving authentication 401 handling. Local/programming/storage exceptions are classified separately from connectivity failures; malformed repository JSON maps to protocol. Server error text is no longer presented. `ScreenState` carries a failure classification and `StateView` maps it to Android string resources; account states continue using their existing localized messages. No token, credential, session payload or query is logged.

Successful JSON requires an `application/json` UTF-8 content type, strict UTF-8 decoding, one complete JSON object, and no more than 2,000,000 bytes by declared length or streamed count. Empty, malformed, truncated, invalid-encoding, over-limit and redirect responses fail explicitly. Redirect following is disabled. A conditional 304 is accepted only for GET with a supplied ETag, and 204 only for logout POST; their `Response.body` is null. Normal response ETag and auth/conditional request headers remain available to repositories. Release HTTPS configuration and the explicit emulator debug address are unchanged; certificate checks are never bypassed.

GET/HEAD may use at most three total attempts for DNS/connectivity, timeout, selected generic transport failures, or HTTP 408, 429, 502, 503 and 504. POST registration, login and logout use one attempt, even after ambiguous failure. Backoff starts at 250/500 ms with bounded jitter; a wait is capped at two seconds. `Retry-After` supports delta seconds and the HTTP-date formats; a requested delay above the wait cap or remaining deadline ends with the HTTP error. Missing/invalid dates use capped backoff. Malformed bodies, TLS, redirects, queue rejection, cancellation and permanent HTTP errors never retry.

`AppServices` retains one 3–4 worker/32-queue I/O pool and adds one shared daemon deadline scheduler. `TaskScope` starts a 15-second monotonic budget at submission, including queue residence, all attempts and waits. Per-attempt connection and read timeouts are capped at 8 and 10 seconds and by remaining budget. A watchdog stops a slow trickle or queued request at the total deadline. The cancellation context registers an active connection and stream; cancellation before or after registration, during a read/write or retry wait, and Activity close disconnects, closes, interrupts and removes queued work. A rejected queue item gets a typed recoverable callback. The scheduler removes cancelled alarms and is shut down with the application services. `RequestTracker` still rejects superseded callbacks.

Repository synchronization and validation remain in place: category snapshots are verified before SQLite writes, remote screens retain last-known-good content, auth `/me` only clears a session on 401, and catalog paging/search still use request tickets. The synchronous repository API means a capped retry wait occupies one I/O worker for at most two seconds per wait; the pool and queue stay bounded. Durable pending revocation and idempotent handling of already invalid logout tokens remain Phase 2B.4 work.

## Tests and evidence

| Check | Result |
|---|---|
| Node.js 20 backend `npm test` | **15/15 passed**, including API v1, hash and migration baselines. |
| Node.js 20 `npm audit --json` | **0 reported vulnerabilities**. |
| Isolated Java 17-target JUnit run | **74/74 passed** across all 19 JVM test classes. Changed pure classes/tests were compiled locally; unchanged classes from the earlier isolated test build were reused. This is not a Gradle/Android compile claim. |
| New deterministic transport/queue tests | Fake connection, clock, waiter and dispatcher cover 503/timeout recovery, maximum attempts, 429 seconds/HTTP dates/invalid/huge values, deadline through retry and queue, cancellation before registration, blocked read/write, pending retry, queue rejection/removal, close suppression, TLS and permanent errors, content-type/UTF-8/JSON/length/redirect/204/304 failures. |
| Real JVM loopback HTTP tests | 503 then GET success with ETag and bearer/conditional headers, 204 logout, 304 screens, one-attempt POST 503, authoritative category fixture through HTTP and Java validation, and a slow trickle stopped by a short test deadline. |
| Android string resource check | XML parsed; zero unresolved `R.string` references. |
| Local Gradle `testDebugUnitTest --no-daemon` | **Blocked before tasks** by JDK 26 / Gradle 8.9 build-script analysis (`Unsupported class file major version 70`); local Android SDK/JDK 17 unavailable. |
| Android instrumentation | Nine methods in source: eight category/SQLite cases including the corrected assertion, plus a prepared `TaskScopeDeviceTest` for actual Handler/lifecycle cancellation. **Not compiled or executed locally.** |
| APK/lint/device | **Not run locally.** No APK was built. Independent online compilation, JVM, lint and instrumentation packaging follow; API 24/current-device execution remains a separate release gate. |

The original authoritative `category-hash-v1-vectors.json` remains byte-for-byte unchanged. Tests used fake connections, loopback HTTP and isolated fixture data, never production endpoints or real user databases.

## Changed files

- Transport and scheduling: `android-boilerplate/app/src/main/java/com/example/shop/network/{ApiClient.java,NetworkFailure.java,RequestContext.java}`, `ui/TaskScope.java`, `AppServices.java`, `ShopApplication.java`.
- Presentation and safe UI copy: `presentation/{FailureKind.java,ScreenState.java,ScreenLoader.java,CatalogController.java,RemoteController.java}`, `ui/{AppActivity.java,StateView.java,CatalogActivity.java,ProductDetailActivity.java,RemoteActivity.java}`, `res/values/strings.xml`.
- JVM tests: `src/test/java/com/example/shop/network/{ApiClientTest.java,ApiClientLoopbackTest.java,RequestContextTest.java}`, `ui/TaskScopeTest.java`, `presentation/{FailureKindTest.java,AuthControllerTest.java,RemoteControllerTest.java,ScreenLoaderTest.java}`, `data/AuthRepositoryTest.java`.
- Prepared device test: `src/androidTest/java/com/example/shop/ui/TaskScopeDeviceTest.java`. The separate prerequisite commit updates `data/CategoryStoreMigrationTest.java` only.
- Documentation: this report, `docs/architecture/ARCHITECTURE.md`, `docs/audit/REQUIREMENTS_MATRIX.md`.

## Remaining verification and limits

The online gate must compile the app/test APKs, run all Gradle JVM tests and lint with JDK 17/SDK 35, and check the exact API/status/header behavior on Android. API 24 and a current device must execute all category migration/repair cases and actual cancellation under slow network, rotation, rapid search/filter changes, queue saturation and repeated navigation. Device tests must also confirm catalog position/paging, auth state and session persistence, remote-screen last-known-good and Glide images. A blocking platform `disconnect()` or stream `close()` may depend on Android's HTTP implementation; stale UI callbacks remain suppressed by scope and ticket checks even if a socket takes longer to release. Do not claim release readiness from JVM or prior-commit APK evidence.

Stop here for independent Phase 2B.3 verification. Phase 2B.4 auth lifecycle, Phase 2C remote manifest protocol, and Phase 3 UI redesign remain outside this phase.
