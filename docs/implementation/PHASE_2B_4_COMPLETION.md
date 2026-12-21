# Phase 2B.4 — authentication reliability and durable session lifecycle

## Baseline and scope

Started from accepted master commit `62b63a11f5334970ae3ff1d7f8da0ac6f26962f7`. The independent `Android_Phase2B3R2_Audit_62b63a1.zip` accepted its online software gate: combined app, unit, lint and instrumentation builds; 104/104 JVM, 15/15 Node, 9/9 live API, 8/8 transport, 3/3 scope, 200/200 deadline and five repeat 37/37 runs. This phase changes authentication lifecycle only. Java, API 24 minimum, Node 20, Express, SQLite, API v1, Glide and the existing presentation architecture remain.

## Changes and design

| Area | Change |
|---|---|
| Server logout | A valid-format bearer token is hashed and its exact row deleted. Initial, repeated, expired and unknown logout all return empty 204. Missing/malformed authorization is 401 and database failure is 500. `/me` remains strict. No other session is revoked. |
| Android state | `AuthLedger.State` contains generation, optional active session and pending token entries with expiry, attempts and due time. `SessionStore` encrypts the entire version-1 JSON record using randomized AES-GCM with version AAD and the shipped `shop_session_aes` Keystore alias, and commits through `AtomicFile`. The write is read back before success. Backup remains disabled. |
| Migration | On first read without an atomic file, decrypt and validate the existing `auth/session` encrypted preference, write/read the new state, then best-effort remove the old entry. A locally expired legacy token becomes inactive but remains queued for revocation. The new file is authoritative after a crash; malformed legacy values, corrupt/newer state or key failure report storage error. Explicit reset has a warning about pending remote sessions and seven-day server expiry. |
| Local signout | Under a short local lock, atomically replace active session with a pending revocation in one commit. A failed commit leaves the active record intact and sends no logout. A confirmed 204 removes only that pending entry in a second durable commit; an ambiguous response or failed acknowledgment leaves it queued. |
| Operations | New sign-in and sign-out advance a repository intent number. Verify captures the identity/token and intent, validates `/me` user ID/email and may clear only that same current token on actual 401. Stale login results cannot become active. Known stale/cancelled login tokens enter cleanup. A replacement sign-in queues this client's old token with the new active session in one commit. The lock is never held over HTTP. |
| Presentation | Controllers receive `AuthUser(id,email)` only. Saved accounts remain unverified until `/me` succeeds. Offline, server, expired, local-storage and pending-revocation outcomes remain distinct. A late old-token retry cannot render a newer active account as signed out. |
| Retry | One app-owned drain runs at a time from the existing bounded executor. Launch, account entry and a 30-second timer trigger due work; manual retry is immediate. Each pass attempts at most four distinct tokens. Persisted exponential backoff is 5 seconds to 1 hour plus bounded deterministic jitter; numeric or RFC 1123 date 429 `Retry-After` can raise the delay up to 24 hours. A 401 or uncertain result remains pending. No Android execution is promised after process death. |
| Capacity | Pending queue maximum is 64. Sign-in preflight reserves one slot for an active account's future logout. No pending token is silently evicted. A concurrent last-slot race after token issuance gets a direct best-effort revoke; if that also fails, finite local storage cannot retain a 65th token and server TTL is the bound. The queue deliberately retains expired entries until 204 or explicit reset to avoid loss under wall-clock changes; prolonged outage can exhaust capacity. |

## Verification performed

- Node 20.20.0: `npm ci`, 18/18 backend tests, `npm audit --omit=dev` with zero reported vulnerabilities. Three new tests cover idempotent, unknown/expired/malformed logout; exact session scoping; DB failure; committed response loss and one explicit retry with wire and delete counts.
- Live Node 20/SQLite plus Java `ApiClient`: 10/10 checks using the accepted audit's `APIRegression` probe with an added repeated-logout assertion. Original seven category vectors/hash, conditional category, screen ETag/304, register/login/profile, first and repeated 204, and `/me` 401 passed over real localhost HTTP. The probe was run from temporary files, not added to the app test suite.
- Isolated JDK host checks: 114/114 JVM methods using unchanged previously compiled Android-free classes plus newly compiled authentication sources/tests; 21/21 focused authentication methods. The focused sources compile with `javac --release 17`. `SessionStore` and the new instrumentation source compile against temporary Android signature stubs, which is syntax evidence only.
- `git diff --check` passes. The original authoritative category fixture remains unchanged; its SHA-256 is `de84819583cda5e935f4891f518c87a10fc9fbb441400e05eda5f42abcd094b0`.

No APK was built locally. Local Android SDK/Gradle compilation and device runtime were not performed. The independent online gate must run JDK17/Gradle8.9/SDK35 `:app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest`, then execute API 24/current-device tests. Prepared `SessionStoreDeviceTest` covers real Keystore encryption, ciphertext inspection, state reopen, pending queue persistence, corruption failure/reset and legacy encrypted-preference migration. Device execution must additionally exercise process death/relaunch, offline and ambiguous logout, slow callbacks, cancellation and actual TLS release configuration. Keystore durability and production TLS are not proven by host stubs.

The accepted audit's `DataExtractionRules` backup lint warning remains open. `android:allowBackup="false"` is unchanged; the online lint gate must verify this warning and backup behavior for the new encrypted file on API 24/current devices. The six prior unused-resource warnings and `ViewConstructor` warning were outside this authentication scope.

## Changed files

`server/src/app.js`, `server/test/auth-logout.test.js`; Android `AppServices.java`, `data/AuthData.java`, `data/AuthLedger.java`, `data/AuthRepository.java`, `data/AuthUser.java`, `data/SessionStore.java`, removed `data/SessionAccess.java`, `presentation/AuthController.java`, `presentation/AuthState.java`, `ui/AuthActivity.java`, `res/values/strings.xml`, authentication JVM tests and `androidTest/data/SessionStoreDeviceTest.java`; `docs/api/AUTH.md`, `docs/ARCHITECTURE.md`, `docs/architecture/ARCHITECTURE.md`, `docs/audit/REQUIREMENTS_MATRIX.md`, this report.

Stop after this phase for the independent software and device gates. Phase 2C remote-screen protocol and Phase 3 redesign are outside this change.
