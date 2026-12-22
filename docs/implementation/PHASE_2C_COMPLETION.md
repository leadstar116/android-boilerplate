# Phase 2C completion — declarative remote screens

Baseline: `e713816ab8eda2d8ac06a40b97e0b163679fa0df` on `master`. The attached Phase 2B.4-R independent audit accepted its host build gate. Its device-only evidence remains open. This phase changes only the Android E-commerce Boilerplate repository.

## Delivered behavior

- The existing `GET /api/v1/screens` remains a schema-v1, 30-page, 64 KiB representation for older clients. Explicit `GET /api/v1/screens/v2?capabilities=core-v1` opts into the 100-page, 256 KiB representation. Unsupported capability requests receive a typed 406. Each representation has its own strong ETag and SQLite publication sequence.
- Node and Java validate exact fields, types, bounded structure and UTF-8 bytes, numeric safe IDs, duplicate keys and IDs, links, action kinds and same-origin image paths. Shared committed vectors pin exact served-byte SHA-256 values. A hash detects content corruption; it does not authenticate a publisher.
- Additive SQLite v2 migration stores immutable content revisions and atomic current pointers. A local operator CLI validates, dry-runs, publishes and rolls back. Rollback publishes a higher generation pointing to retained content. Ten publication events per variant are retained. The public API has no publication endpoint.
- Android keeps two validated `AtomicFile` slots and imports the former preference cache only after readback of a durable verified record. Refresh uses the v2 ETag only with a valid v2 cache, retries an unexpected cacheless 304 once, advances generation on same-body 304, and prevents stale/cancelled/lower-generation writes. Last valid content remains usable after an invalid, unsupported or offline refresh.
- Explore uses a recycled `RecyclerView` directory and one generic `RemoteActivity` for logical pages. A fixed native registry renders only heading, text, image and button. Existing typed navigation remains the only action dispatcher. Glide loads bounded images from validated same-origin paths. Removed pages show an Explore recovery control.

The contract, migration and compatibility details are in [REMOTE_SCREENS.md](../api/REMOTE_SCREENS.md). Operator steps and the pending install-once device sequence are in [REMOTE_SCREENS_RUNBOOK.md](../operations/REMOTE_SCREENS_RUNBOOK.md). A new logical page or changed content that uses these installed blocks/actions can be published without replacing the APK. A new native renderer, action, permission or executable behavior requires a reviewed APK release.

## Changed files

| Area | Files |
| --- | --- |
| Android transport and validation | `android-boilerplate/app/src/main/java/com/example/shop/network/{ApiClient,StrictJson}.java`, `update/{ScreenManifest,RemoteCache}.java` |
| Android repository and presentation | `android-boilerplate/app/src/main/java/com/example/shop/data/{ScreenRepository,RemoteCacheFiles}.java`, `presentation/RemoteController.java`, `ui/{RemoteActivity,RemoteBlockRenderer,RemotePageAdapter}.java`, `res/values/strings.xml` |
| Android tests | `android-boilerplate/app/src/test/java/com/example/shop/{data/ScreenRepositoryTest,update/ScreenManifestModernTest,presentation/RemoteControllerTest}.java`, `app/src/androidTest/java/com/example/shop/data/RemoteCacheDeviceTest.java` |
| Server | `server/src/{app,migrations,screen-manifest,screen-store}.js`, `server/tools/{screens-cli,build-screen-vectors,screen-bench}.js`, `server/examples/screens/{baseline,new-page,modified-page,incompatible}.v2.json` |
| Server tests and fixture | `server/test/{api,auth-logout,migrations,screens}.test.js`, `server/test/fixtures/screen-manifest-v2-vectors.json` |
| Documentation and probe | `docs/api/REMOTE_SCREENS.md`, `docs/operations/REMOTE_SCREENS_RUNBOOK.md`, `docs/architecture/ARCHITECTURE.md`, `docs/audit/REQUIREMENTS_MATRIX.md`, this report, `scripts/probes/RemoteLiveProbe.java` |

The original `category-hash-v1-vectors.json` was not changed; its SHA-256 remains `de84819583cda5e935f4891f518c87a10fc9fbb441400e05eda5f42abcd094b0`. Existing catalog, authentication, pagination, category cache and API v1 fields were retained.

## Verification actually run

| Check | Command or method | Result |
| --- | --- |
| Dependency install | Node `v20.20.0`, npm `10.8.2`; `cd server; npm ci` | Passed, 114 packages installed |
| Complete backend suite | `cd server; npm test` | **25/25 passed**, including all 18 baseline tests; rerun after final server test edit |
| Production dependency audit | `cd server; npm audit --omit=dev` | 0 vulnerabilities reported |
| Isolated Java suite | `javac --release 17` against existing local Android stubs and JUnit; `org.junit.runner.JUnitCore` over every `app/src/test/java/*Test.java` | **136/136 passed**, including all 126 baseline tests |
| Instrumentation source check | `javac --release 17` of `RemoteCacheDeviceTest.java` against local test stubs | Compiled; **not** an Android Gradle/instrumentation build |
| Live API regression | Existing `APIRegression.java` against a temporary Node/SQLite HTTP server | **10/10 passed** earlier in this implementation session |
| Live no-rebuild update | `RemoteLiveProbe.java` against Node/SQLite on localhost and the local CLI | Passed: same Java parser/transport saw baseline generation 1, new-page generation 2, rollback generation 3; no client rebuild between requests |
| Prior deterministic probes | Transport wire, scope, deadline, cancellation, terminal outcome, worker ownership, auth capacity and sign-out boundary probes against the changed `ApiClient` | Passed earlier in this implementation session: wire 8/8, scope 3/3, deadline 200/200, with cancellation and auth assertions intact |
| Category fixture | `Get-FileHash category-hash-v1-vectors.json -Algorithm SHA256` | Original required digest unchanged |
| Diff hygiene | `git diff --check` | Passed |

The repeatable workload command is `cd server; node --expose-gc tools/screen-bench.js`. On Node `v20.20.0` it parsed, validated and selected a page from a 124,332-byte, 100-page, 2,000-block document 100 times: median **2.6407 ms**, p95 **3.8682 ms**. `process.memoryUsage()` before and after the 100 parses, with one pre-run GC, showed heap used 3,593,960 → 9,856,136 bytes and RSS 31,625,216 → 68,673,536 bytes. These are one local process measurement, not Android rendering or device memory claims.

## Open verification and operating limits

No APK was built locally. The independent online gate still must run `:app:assembleDebug`, `:app:testDebugUnitTest`, `:app:lintDebug` and `:app:assembleDebugAndroidTest` with JDK 17, Gradle 8.9 and SDK 35, then verify package, manifest and signing. Actual `AtomicFile`, API 24/current device navigation, offline/relaunch, 304, install-once update and rollback instrumentation remain unexecuted. The manual device sequence records the unchanged installed APK hash/version/certificate before and after publication. Production TLS trust and operator access control must be reviewed before a real publication. This work does not add executable updates or start the Phase 3 visual redesign.
