# Phase 2B.3-R2 — cancellation and deadline race remediation

**Base:** independently audited 870f92453d63fea2c688ed4442369941658342ea on master. The supplied audit ZIP was reviewed, including the independent DeadlineRaceProbe, WorkerOwnershipProbe and TerminalOutcomeProbe source and logs. This change addresses only those R2 findings. The prior category assertion correction, strict JSON, non-replayed POST, conditional 304, migrations, hash fixture, API v1 and presentation tickets remain intact. No backend source, minSdk, dependency, UI design or later-phase authentication behavior changed.

## Before and after

The prior online combined gate assembled the debug app/test APKs and passed lint, but Gradle JVM tests were 91/92: slowTrickleCannotOutrunTotalDeadline received an unchecked platform exception. The independent 200-run probe saw 187 TIMEOUT and 13 RuntimeException results after asynchronous disconnect. A paused cleanup submission let a released worker receive a stale interrupt, and pausing ETag retrieval let direct HEAD return success after expiry.

The same independent probe source, compiled against the revised production classes, now reports 200/200 typed TIMEOUT, no stale worker interrupt, and typed TIMEOUT for HEAD. Original wire probes remain 8/8, scope probes 3/3, and real cancellation returns promptly with a CANCELLED worker outcome. The retained slow-trickle JUnit case and a new 200-iteration checked-in JUnit case both pass. The 200-iteration case counts one actual GET per iteration and asserts every worker outcome; five repeated runs of the 37-test timing-sensitive subset passed, including that 200-iteration case each time.

## State and ownership decisions

RequestContext has ACTIVE, CANCELLED, EXPIRED and FINISHED states. State transitions and worker/connection/stream ownership are guarded by one lock. Cancellation or expiry captures the old resources and worker under that lock, submits physical cleanup outside it, then revalidates that the same worker is still registered before interrupting under the lock. Worker leave and normal completion take that lock. A worker released before revalidation cannot receive an old interrupt; cancellation before worker entry is observed at its first request check.

Connection and stream release decide ownership under the same lock. If cancellation has captured a resource, the request worker waits only for the cleanup submission decision. Accepted cleanup owns the resource; a rejected bounded cleanup submission leaves worker-finally teardown responsible. An injected executor that runs inline is redirected to the bounded daemon fallback pool; a regression proves the submitting thread does not close the connection. No physical close runs on the UI caller, deadline scheduler or ownership lock. A blocked platform I/O operation may still hold the request worker until the OS transport releases it.

ApiClient claims each final response or error after header/body processing, strict parsing and retry selection. If cancel/expiry won earlier, a typed CANCELLED/TIMEOUT replaces a stale status, success or platform RuntimeException, with the original exception retained as diagnostic cause. An active programmer exception remains unchanged. Direct requests atomically mark their owned context FINISHED at the final boundary; an Activity-owned context remains open for later repository calls, and each operation linearizes at its final check. A package-local completion hook makes the post-parse boundary deterministic in tests. Repository pre-commit checks and atomic SQLite/preference commits remain as in Phase 2B.3-R.

## Verification actually performed

| Check | Result |
|---|---|
| Isolated Java 17-target JUnit | 104/104 passed across 21 classes; all 92 prior methods retained |
| Repeated timing-sensitive JUnit subset | Five runs of 37/37; includes 200 slow-trickle iterations per run |
| Independent new probes | DeadlineRaceProbe 200 TIMEOUT / 0 other outcomes; WorkerOwnershipProbe stale interrupt false; TerminalOutcomeProbe HEAD TIMEOUT |
| Independent prior probes | TransportProbe 8/8, ScopeProbe 3/3; RealCancellationProbe caller returned before 350 ms and worker CANCELLED |
| Node 20.20.0 npm ci, npm test, npm audit --omit=dev | 15/15 backend tests; 0 reported production dependency vulnerabilities |
| Live Node/SQLite to Java APIRegression | 9/9, including original category hash, ETag/304, register/login/profile/logout/401 |
| Original fixture SHA-256 | de84819583cda5e935f4891f518c87a10fc9fbb441400e05eda5f42abcd094b0, unchanged |
| Android instrumentation | 15 methods prepared, including two new terminal/ownership cases. New sources compiled only with isolated runner stubs; no Android device execution |
| Local Gradle | JDK 26 / Gradle 8.9 incompatibility stops before test compilation; no Gradle pass claimed |
| APK and lint for this commit | Not built or run locally; no APK built |

The earlier online debug APK, instrumentation APK and lint success apply to the audited base commit, not this commit.

## Changed files

- Production: android-boilerplate/app/src/main/java/com/example/shop/network/ApiClient.java and RequestContext.java.
- JVM regression tests: network/ApiClientRaceTest.java, ApiClientLoopbackTest.java and RequestContextTest.java; ui/TaskScopeTest.java.
- Prepared Android tests: network/RequestContextDeviceTest.java.
- Documentation: docs/architecture/ARCHITECTURE.md, docs/audit/REQUIREMENTS_MATRIX.md and this report.

## Remaining gate

The independent online JDK 17/Gradle 8.9/SDK 35 gate must run the combined app, JVM, lint and instrumentation compilation tasks. API 24 and a current device must execute all relevant instrumentation and verify Android socket behavior, lifecycle suppression, worker reuse, cache/session state and APK installation. The bounded cleanup model cannot guarantee immediate worker release when platform I/O ignores interruption; terminal UI callbacks and the deadline scheduler remain independent of that physical delay. Stop here before Phase 2B.4, Phase 2C or UI redesign. The enclosing Git commit is the Phase 2B.3-R2 implementation; its full SHA is reported with the push result.
