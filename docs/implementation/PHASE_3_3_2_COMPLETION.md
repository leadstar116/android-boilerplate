# Phase 3.3.2 completion — native Account and Authentication

Baseline: clean `master` at `306e8bcec266ee86029fb3d8e70596e1425f2aaa`. The independent Phase 3.3.1-R ZIP audited that exact commit and recommended proceeding. It passed online JDK17 app/test APK packaging, 176/176 Android JVM tests, 33/33 Node 20 tests, 0 lint errors/9 warnings (eight prior advisories and one unchanged test-runner freshness advisory), all previous host probes and 10,120 live catalog products. No device execution or measured native visuals/performance occurred in that audit.

## Implementation

- `AuthViewPolicy` is a pure Java, table-testable projection of `AuthState`, login/register mode, and controller retry/reset capabilities. It decides identity, verified copy, form, pending warning and permitted actions for every Kind, including malformed no-user `VALID`. Only a real user in `VALID` may display signed-in copy. HTTP 400/401/409/429 map to safe mode-aware messages; raw response bodies never reach UI.
- `AuthActivity` renders one persistent native form and account body through that policy. It keeps visible labels, 50dp fields and buttons, a 48dp or larger password reveal, native email/Next and password/Done input, field-associated validation with focus, a scrolling body, shared surfaces/colors, a top-level bar and existing bottom navigation. Login/register toggling preserves live email while clearing password. Progress/error updates do not recreate input fields.
- Password view state is disabled. Password text is cleared on mode change, auth completion, backgrounding, save/recreation and destruction. The reveal action preserves cursor and changes its accessible description. `FLAG_SECURE` protects Account screenshots; OS autofill hints remain enabled on API 26+. Bundle/navigation state retains only form mode and in-progress reset/sign-out reconciliation flags, never password, token or email.
- `AuthController` adds explicit `RESETTING` progress, blocks duplicate/incompatible actions, and reconciles a confirmed local reset before the UI switches registration to login. Cancellation or failure leaves mode intact. Capacity failure blocks another sign-in until the pending ledger clears; retrying a prior revocation cannot falsely sign out a newer verified user or displace active verification. These are presentation/controller guards; `AuthRepository`, encrypted store, ledger, backend, SQLite schema, category fixture, API and remote protocol are unchanged.

The previous behavior cleared register mode before an attempted reset and rebuilt form Views on later states. This phase moves mode change to confirmed `SIGNED_OUT` after reset. Sign-out also selects login only after a local sign-out/expiry outcome. Ordinary tab switching and recreation preserve mode. A capacity-blocked user may still inspect either form mode, but submit remains disabled in both.

## Changed files

| Area | Files |
|---|---|
| Presentation | `android-boilerplate/app/src/main/java/com/example/shop/presentation/{AuthViewPolicy,AuthController,AuthState}.java` |
| Native Account | `android-boilerplate/app/src/main/java/com/example/shop/ui/AuthActivity.java`, `android-boilerplate/app/src/main/res/values/strings.xml` |
| Regressions | `android-boilerplate/app/src/test/java/com/example/shop/presentation/{AuthViewPolicyTest,AuthControllerTest}.java`, `android-boilerplate/app/src/androidTest/java/com/example/shop/ui/AuthDeviceTest.java` |
| Documentation | `docs/architecture/ARCHITECTURE.md`, `docs/audit/REQUIREMENTS_MATRIX.md`, this report |

## Verification actually performed

- Isolated Java 17 compilation and JUnit execution: **183/183** methods, including prior 176. New tests cover the full Kind × user × pending × mode policy matrix, 400/401/409/429 and validation bounds, reset progress/failure/success, capacity lock/recovery, prior-session retry during verification, and a newer verified account during an older revocation retry. App and prepared Android instrumentation Java sources passed an isolated Android/AndroidX API-signature compile. This is not Gradle packaging or runtime execution.
- Unchanged independent audit probes compiled from the attached ZIP and passed: navigation **9/9**, foundation **12/12**, anchor ticket **14/14**, Catalog replay **15/15**, Detail **2/2**, theme **100,000** opaque colors.
- Node **20.20.0** `npm ci`, all **33/33** backend tests, and `npm audit --omit=dev --audit-level=low` with **0** findings. An isolated in-memory SQLite live server passed synthetic registration, duplicate/400/401 responses, two concurrently valid sessions, idempotent logout, token revocation and independent survival of the other session. A separate isolated limiter returned 429 for both login and registration. No actual user credentials were used.
- A separate temporary seeded SQLite fixture returned **10,120 unique ordered IDs over 506 real HTTP pages**, correct full/conditional categories, the seeded mug/category-2 IDs 6/38/70/102, detail and 404. On that scratch database, the unchanged Java transport/parser probes passed remote v2 publish/higher-generation rollback and frozen v1 baseline/304/compatible publication. The scratch server was stopped. No production or owner database changed.
- Local `gradlew.bat testDebugUnitTest --no-daemon` stopped before tasks under installed JDK 26: `Unsupported class file major version 70`. No APK or instrumentation APK was built locally. `adb` is unavailable in this shell. The new instrumentation source is prepared and compiled only; **0 device tests were executed**.

## Remaining gate and limits

Run the independent online JDK17 `assembleDebug`, `testDebugUnitTest`, `assembleDebugAndroidTest`, `lintDebug` gate on this commit. Review any new functional lint warning against the prior zero-error/nine-warning baseline. Execute Account instrumentation and actual auth scenarios on disposable API24 and current Android: 320×844, 390×844, 470×844 and 640×390dp; 100/130/200% font; gesture and three-button navigation; keyboard shown/hidden; TalkBack labels/focus; tab/Remote→Account→Back; saved-session verification, reset cancel/failure/success, prior-session pending and a newer valid account. No native geometry, screenshots, Android frame/heap, device request counts or accessibility observations are claimed here. `FLAG_SECURE` intentionally prevents Account screenshots; use nonsecret layout measurements and accessibility inspection for that screen. Carry Catalog R4 IME/footer/ticket geometry through the device gate without changing its code absent a reproduced failure.

Stop after the independent Phase 3.3.2 gate. Settings/Theme and Explore/Remote remain later phases.
