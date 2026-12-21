# Phase 2B.3-R — targeted networking and Gradle-test remediation

**Base:** baa9815a80b6b75036707a81d50a014a352a8642 on master. Prerequisite test-only correction 4e728ab remains intact. The supplied independent audit ZIP was reviewed, including its ScopeProbe, TransportProbe, RealCancellationProbe, APIRegression source and logs. Its instructions are audit evidence; the owner's Phase 2B.3-R request defines this scope. No category hash fixture, SQLite migration, API v1 route, Glide, theme, UI design, backend source or Android minimum API was changed.

## Corrections

1. **R1 — Gradle test source:** ApiClientLoopbackTest retains its five original scenarios and adds fault cases. A test-only ServerSocket/HTTP harness replaces com.sun.net.httpserver, which the audited Gradle unit compiler could not resolve. Received requests are parsed and counted at the socket. No Android runtime dependency was added.
2. **R2 — cancellation:** RequestContext claims cancellation or expiry atomically, interrupts the request worker, and dispatches platform stream/socket teardown to a separate bounded cleanup executor. AppServices owns 1–2 cleanup workers and a 32-item queue in addition to its existing I/O and deadline pools. UI-facing cancel and the single deadline scheduler do not call disconnect/close. Scope completion maps an expired worker exception to TIMEOUT; a cancellation that wins first suppresses the callback, including one already posted. The deadline winner still receives TIMEOUT if cancelled later. Cleanup rejection never runs close on the caller or scheduler; the request worker uses its finally path as fallback. This can keep one I/O worker occupied if platform teardown blocks. Completed requests are not interrupted after their worker has been released.
3. **R3 — strict JSON:** StrictJson validates RFC 8259 syntax and constructs the response object without lenient org.json parsing. It rejects single/unquoted keys, trailing commas, duplicate decoded keys, comments, raw control/NUL, bad escapes/surrogates, leading-zero or malformed numbers, non-object roots and trailing data. It preserves integer precision and the existing category hash contract. Limits: 2,000,000 body bytes, 64 nesting levels, 100,000 values and 1,024 characters per number. Strict UTF-8 and full framing checks remain in ApiClient. Category, screen and auth repositories check cancellation before starting cache/session writes.
4. **R4 — POST replay:** All POSTs, including null-payload logout, use fixed-length output streaming; the zero-body path opens and closes the output stream. Real loopback tests count exactly one received register, login and logout POST after ambiguous EOF, and one logout after deadline. GET retry and bearer/ETag headers remain intact.
5. **R5 — conditional 304:** A conditional GET accepts a positive Content-Length on 304 as the selected 200 representation length. It returns null body and keeps cached manifest semantics. An unconditional 304 and observable actual body remain errors. Logout 204 behavior is unchanged.

## Before and after evidence

The independent audit reported app/test APK and lint build-only success on the prior commit, but combined Gradle unit compilation failed on the com.sun server import. Its host probes passed only 1/8 transport cases and 0/3 controlled scope cases; a real JDK cancellation caller remained blocked past 350 ms. These are prior-commit findings, not Android-device observations. The replacement tests now exercise equivalent malformed wire inputs, actual POST counts, representation-length 304, blocked cleanup, concurrent deadlines, typed expiry, cleanup saturation fallback and a real slow-body cancellation. Local isolated JUnit passes 92/92 across 20 classes, retaining all 74 prior methods. Five repeated runs of the timing-sensitive ApiClient/RequestContext/TaskScope subset passed 23/23 each. The original fixture digest remains de84819583cda5e935f4891f518c87a10fc9fbb441400e05eda5f42abcd094b0.

| Check | Actual result |
|---|---|
| Node 20.20.0 npm ci, npm test | 15/15 backend tests passed |
| Node 20 npm audit --json | 0 reported vulnerabilities |
| Java 17-target isolated JUnit | 92/92 passed; changed pure Java and test sources compiled locally, unchanged prior classes reused |
| Real Node 20/SQLite to revised Java API client | 9/9 passed using the audit's APIRegression probe: categories/hash, unchanged, screens ETag/304, register/login/profile/logout/401 |
| Android test sources | Existing nine methods retained; four more prepared (strict parser path, real socket cancellation, ambiguous logout POST and conditional 304), 13 total. Both new test files passed isolated syntax compilation with temporary runner stubs, not Android compilation |
| Local Gradle testDebugUnitTest | Attempted; stopped before task execution on JDK 26 / Gradle 8.9 with Unsupported class file major version 70. No local JDK 17/Android SDK |
| APK, lint, instrumentation runtime for this commit | Not run locally; no APK built |

## Changed files

- Production: AppServices.java; data/AuthRepository.java, CategorySynchronizer.java and ScreenRepository.java; network/ApiClient.java, RequestContext.java and new StrictJson.java; ui/AppActivity.java and TaskScope.java.
- JVM tests: data/AuthRepositoryTest.java and CategorySynchronizerTest.java; network/ApiClientTest.java, ApiClientLoopbackTest.java, RequestContextTest.java, new LoopbackServer.java and StrictJsonTest.java; ui/TaskScopeTest.java.
- Prepared device tests: ui/TaskScopeDeviceTest.java and new network/StrictJsonDeviceTest.java.
- Documentation: ARCHITECTURE.md, REQUIREMENTS_MATRIX.md and this report.

## Remaining gate

The independent online JDK 17/Gradle 8.9/SDK 35 gate must compile app and instrumentation sources, execute every Gradle unit test and lint, and confirm the exact API/status behavior. API 24 and a current device must run category storage and new network instrumentation, including platform disconnect, ambiguous POST, 304 framing and lifecycle/navigation under slow or saturated connections. A bounded cleanup queue protects UI/timer responsiveness; if saturated, a worker may remain occupied in platform close until that implementation returns. No release or device-runtime claim follows from host tests. Stop before Phase 2B.4, Phase 2C and UI redesign.
