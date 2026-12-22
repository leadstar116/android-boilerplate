# Phase 2C-R completion — remote-screen gate remediation

Baseline: `2afcaa060561df1a8d11dcac38e59e6749538d7c` on `master`. The attached independent Phase 2C audit held its gate after two real Gradle unit-test fixture failures, one lint NewApi error and four reproduced integrity/compatibility defects. This report distinguishes that audit evidence from local remediation evidence. The work remains limited to Phase 2C-R.

## Corrections and decisions

1. **R1, fixture and old-client parity:** `FixturePaths` searches at most eight parent directories from the worker cwd and reports the starting path if the single checked-in shared fixture is missing. The test-only `LegacyScreenManifest` is the e713816 source with only its package and class name changed. The live wire probe feeds the actual v1 HTTP baseline, 304 and a published valid v1 response to that frozen parser. Both root and app cwd JVM suites now pass.
2. **R2, API 24:** `ScreenManifest` compares a `BigInteger` with the safe ID maximum before calling API24-available `longValue()`. Tests cover the safe maximum, overflow, signed-long boundary, negative/fractional/exponent/string and long lexemes for product/category IDs, plus schema version. Instrumentation prepares an oversized ID through a fake HTTP connection and the real `ApiClient` parser path. The old API31-only call is removed without a lint suppression.
3. **R3, publication parity:** Both validators reject strings made only of U+0020 spaces, matching the old Java ASCII `trim()` behavior after control-character rejection. Leading/trailing text and non-ASCII whitespace remain valid. Node rejects a leading UTF-8 BOM before decoding or publishing, preserving exact-byte digest/ETag meaning. A stored incompatible current revision causes GET to fail rather than being rewritten; a known compatible retained revision can be republished by controlled rollback. Shared vectors gained one positive and six negative cases plus a BOM byte vector; existing vector hashes remain unchanged.
4. **R4, revision identity:** Additive SQLite v3 stores one allocator high-water row. The v2 migration seeds it above the largest retained ID and the sum of current variant generations, then allocation advances in the same immediate publication transaction. The v1/v2 DDL and checksums remain intact. Rollback now requires the expected 64-character digest and refuses a mismatch before mutation. Pruned IDs never become new content IDs. Historical ID reuse in a pre-remediation v2 file cannot be reconstructed; the expected digest protects operator selection. Restoring an older database backup also restores its allocator and generation state and requires coordinated recovery.
5. **R5, durable cache:** Format-2 records checksum a domain-separated, length-prefixed encoding of variant, generation, revision ID, ETag, content digest and exact raw text. The checksum detects accidental corruption, not publisher forgery. New records are validated on readback. Old six-field slots remain usable offline after content validation, but their unprotected generation and ETag are never used as high-water marks or conditional request keys. A fresh verified server response establishes trusted metadata. `AtomicFile` reads stop at 700,000 bytes before parsing; write/readback failures are distinct from stale or equal-generation conflicts. The other good slot remains available.

The v1/v2 route shapes, HTTP status and strong ETag semantics, renderer/action allowlist, category/auth/catalog functionality, Java/API24/Glide architecture and APK-only distribution remain unchanged. The newly unused `discover` string was removed; historical lint warnings were not hidden.

## Changed files

| Area | Exact paths |
| --- | --- |
| Android production | `android-boilerplate/app/src/main/java/com/example/shop/data/RemoteCacheFiles.java`, `data/ScreenRepository.java`, `update/RemoteCache.java`, `update/ScreenManifest.java`, `app/src/main/res/values/strings.xml` |
| Android JVM and device tests | `android-boilerplate/app/src/test/java/com/example/shop/data/ScreenRepositoryTest.java`, `update/ScreenManifestModernTest.java`, `update/FixturePaths.java`, `update/legacy/LegacyScreenManifest.java`, `app/src/androidTest/java/com/example/shop/data/RemoteCacheDeviceTest.java` |
| Server production and operator CLI | `server/src/migrations.js`, `server/src/screen-manifest.js`, `server/src/screen-store.js`, `server/tools/screens-cli.js`, `server/tools/build-screen-vectors.js` |
| Server tests/examples | `server/test/migrations.test.js`, `server/test/screens.test.js`, `server/test/fixtures/screen-manifest-v2-vectors.json`, `server/examples/screens/legacy-compatible.v1.json` |
| Probes and docs | `scripts/probes/RemoteLiveProbe.java`, `scripts/probes/RemoteLegacyWireProbe.java`, `docs/api/REMOTE_SCREENS.md`, `docs/operations/REMOTE_SCREENS_RUNBOOK.md`, `docs/architecture/ARCHITECTURE.md`, `docs/audit/REQUIREMENTS_MATRIX.md`, this file |

The authoritative `category-hash-v1-vectors.json` was not edited. Its SHA-256 is `de84819583cda5e935f4891f518c87a10fc9fbb441400e05eda5f42abcd094b0`.

## Verification actually executed

| Check | Method | Result |
| --- | --- | --- |
| Node install and suite | Node 20.20.0, npm 10.8.2; `cd server; npm ci; npm test` | 114 packages installed; **32/32 backend tests passed**, preserving all 25 prior tests; the final added concurrent-CLI test was also run directly |
| Production dependency audit | `cd server; npm audit --omit=dev` | 0 vulnerabilities reported |
| Shared validation vectors | Same checked-in JSON used by Node and Java tests | 6 valid SHA-256 vectors, 14 invalid JSON vectors, malformed UTF-8/BOM/oversize byte cases passed |
| Isolated JVM suite | `javac --release 17` with local Android signature stubs and JUnit; all `*Test.java` classes from root and `android-boilerplate/app` cwd | **143/143 passed in each cwd**, preserving all 136 prior tests |
| Instrumentation source | `javac --release 17` against local test stubs | Compiled; **not** Android Gradle or device evidence |
| Live API | Audit `APIRegression.java` against disposable Node/SQLite HTTP server | **10/10 passed** |
| Live updates and old-client parity | `RemoteLiveProbe.java` and `RemoteLegacyWireProbe.java` against the same live test server | v2 baseline → new page → higher-generation rollback passed; frozen e713816 parser accepted real v1 baseline, 304 and published compatible v1 response |
| Prior transport/auth probes | Recompiled audit probe sources with current client classpath, then ran wire, scope, cancellation, deadline, worker ownership, terminal outcome, auth capacity and sign-out boundary | Wire **8/8**, scope **3/3**, deadline **200/200**, prompt cancellation, no stale interrupt, typed timeout, zero untracked known auth tokens and prompt PENDING sign-out passed |
| Source hygiene | `git diff --check`, category fixture SHA-256, source scan for `longValueExact` | No whitespace errors; original fixture hash unchanged; API31 call absent |

## Remaining gate and operating limits

No APK was built locally. The independent online gate must rerun `:app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest` with JDK17/Gradle8.9/SDK35 and verify the APK/manifest/signing. Actual API24/current Android instrumentation for `AtomicFile`, transport numeric rejection, offline/relaunch, migration and install-once update/rollback remains unexecuted. Real AndroidKeyStore, Android socket behavior and release TLS are also separate device gates. The prior audit's debug APK packaging is evidence only for the audited **old** commit; its lint failed and its unit tests had two fixture failures. The updated sources have not passed that online gate yet. Production publication still requires trusted TLS and controlled local operator access. Phase 3 design is not started.
