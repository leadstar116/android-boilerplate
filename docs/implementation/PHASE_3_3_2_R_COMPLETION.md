# Phase 3.3.2-R completion — Account state reconciliation

Baseline: clean `master` at `7f06a039600c9bfee0b3954258f44736bbdb03d5`. The independent Phase 3.3.2 audit passed online JDK17 app/test APK packaging, 183 JVM tests, 33 Node20 tests and lint with 0 errors/12 warnings. Its unchanged `AuthTransitionAuditProbe` reproduced **6 passed, 5 failed** across F1–F3. It did not run on a device. This remediation changes Account presentation/controller behavior only; the auth repository, encrypted ledger, backend, API, SQLite schema, category fixtures and remote protocol are unchanged.

## Findings and corrections

| Finding | Correction | Regression evidence |
|---|---|---|
| F1 — a ledger notification during a failed sign-in was discarded | `AuthController` defers the notification until every sign-in outcome and reads durable `current()` in a separate generation-owned lane. Known HTTP/transport/storage failure status stays visible; pending reflects the read. A capacity block clears only after a readable no-pending ledger. No registration/login request is replayed. | Unchanged audit probe now 11/11; `AuthReconciliationTest` covers both modes, 400/401/409/429, offline, timeout, storage, null, success, capacity drain, later explicit submit, repeated events and stale/closed reads. |
| F2 — an older token acknowledgement cancelled an explicit local sign-out | Ledger reads no longer use the sign-out request's cancellation purpose. A same-account active read keeps `SIGNING_OUT` and updates pending; durable local absence settles even with a suppressed callback. A newer different identity supersedes the old action; an active account after real sign-out failure remains visible with retry. | Unchanged audit positive/negative controls and deterministic callback-before/after-commit, old ACK, delayed read, failure, newer identity and late callback cases. |
| F3 — an ambiguous reset ignored a durable empty ledger | Notifications during `RESETTING` are retained. After timeout/null completion, only a readable `MISSING`/no-pending local state confirms success. Unreadable/active and definitive false/cancel outcomes remain storage recovery. Reset is never replayed automatically. | Unchanged audit probe plus timeout-before/after-event, active, false, cancellation and close JUnit cases. |
| Hidden Account completion could restore the old Register anchor | `NavigationState` snapshots a mode generation separate from route generation. `AuthActivity` defers Login selection while hidden and applies it on reentry only if no newer form choice changed that generation. | Mode generation/ABA/snapshot host test and prepared native hidden reset/sign-out/newer-choice instrumentation. |

The active Account request and ledger read have separate `RequestTracker` purposes. An explicit new intent invalidates read generation before cancellation; completed or cancelled stale callbacks cannot settle another intent. Local signed-out means the active session was durably removed, not that every queued remote revocation received HTTP 204. A reset confirmation dialog and password clearing remain in the Activity. Two unused strings newly reported by the prior lint run were removed after checking for references; the prior dependency freshness advisory was left untouched.

## Changed files

| Area | Files |
|---|---|
| Controller | `android-boilerplate/app/src/main/java/com/example/shop/presentation/AuthController.java` |
| Native Account and route mode | `android-boilerplate/app/src/main/java/com/example/shop/ui/{AuthActivity,NavigationState}.java`, `android-boilerplate/app/src/main/res/values/strings.xml` |
| Regression tests | `android-boilerplate/app/src/test/java/com/example/shop/presentation/AuthReconciliationTest.java`, `android-boilerplate/app/src/test/java/com/example/shop/ui/NavigationStateTest.java`, `android-boilerplate/app/src/androidTest/java/com/example/shop/ui/AuthDeviceTest.java` |
| Documentation | `docs/architecture/ARCHITECTURE.md`, `docs/audit/REQUIREMENTS_MATRIX.md`, this report |

## Verification performed on this worktree

- Isolated Java `javac --release 17` and JUnit 4.13.2 execution: **195/195** methods, including all previous 183. This uses the prior isolated host classpath, the updated controller/navigation sources and new tests. It is not an Android runtime or Gradle packaging result.
- The audit ZIP's unchanged Java probes compiled from source and passed: Account transition **11/11** (baseline 6/11), navigation **9/9**, shared foundation **12/12**, anchor tickets **14/14**, Catalog replay **15/15**, Detail loader **2/2**, and theme **100,000** opaque RGB cases.
- Isolated Android/AndroidX API-signature `javac --release 17` compile passed for the changed native Activity, navigation state and prepared `AuthDeviceTest` using an existing generated-resource signature and a temporary `BuildConfig` stub. No app or test APK was built. Device instrumentation has **0 executed** methods.
- Node **20.20.0** `npm ci`, `node --test`: **33/33**; `npm audit --omit=dev --audit-level=low`: **0 vulnerabilities**. The first local install attempts had an environment setup failure: `--ignore-scripts` omitted the SQLite native addon, then the lifecycle script inherited Node24 from PATH. Repeating normal `npm ci` with Node20 first on PATH succeeded, followed by the passing results above. No backend files changed.
- Isolated live Node20/SQLite HTTP checked **10,120 ordered unique products over 506 pages**, category hash/conditional response, seeded mugs 6/38/70/102, detail/404, v1/v2 conditional 304, synthetic two-session authentication and idempotent logout. Separate unchanged Java remote probes against a scratch SQLite server passed v2 publication with higher-generation rollback and frozen v1 baseline/304/compatible publication. No owner database was accessed or modified.
- Local `gradlew.bat testDebugUnitTest --no-daemon` stopped before tasks under installed JDK 26 with `Unsupported class file major version 70`. No local APK build was attempted. `git diff --check` passed before commit.

## Independent gate and remaining limits

The online JDK17 gate must run `assembleDebug`, `testDebugUnitTest`, `assembleDebugAndroidTest` and `lintDebug` on the committed head. The audit's lint baseline was 0 errors/12 warnings; removal of the two unused strings predicts fewer warnings, but no new lint count is claimed here. Run the prepared Account instrumentation on disposable API24 and current Android, including a real ledger ACK during sign-out, reset completion before/after callbacks, hidden Account return through tabs/Remote Back, newer mode choice, recreation, keyboard actions, password visibility and clearing. Inspect nonsecret geometry/accessibility at 320×844, 390×844, 470×844 and 640×390dp, 100/130/200% font, TalkBack, touch targets and gesture/three-button navigation. Keep `FLAG_SECURE`; Account screenshots are not required.

No actual device, Android Keystore, local session persistence, frame/heap, Glide image cache, category cache corruption/repair or native Catalog anchor/IME geometry claim is made. Carry those previous runtime gates forward. Stop after independent Phase 3.3.2-R verification; Phase 3.3.3, Settings/Explore changes and auth protocol redesign remain outside this work.
