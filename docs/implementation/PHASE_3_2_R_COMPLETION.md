# Phase 3.2-R — foundation navigation and shared-control remediation

Baseline: `master` at `1d561be98ff29d14446c6e58b9dc068d1401d6b3`. The independent ZIP audit passed its Android build gate (153 JVM tests, 32 Node tests, app and instrumentation APK packaging, lint 0 errors/13 warnings) but held behavior acceptance. This change is limited to the shared native foundation, tests and documentation. It does not add Phase 3.3 screen bodies, backend/schema/protocol changes, dependencies or an APK build.

## Audit reproduction and corrections

The unchanged `evidence/NavigationAuditProbe.java` from `Android_Phase32_Audit_1d561be.zip` was compiled against the untouched baseline `NavigationState.java` with `javac --release 17`. It reported **7 passed, 2 failed**: nested Shop A→B→C returned B twice, and an older directory position with the same route revision overwrote a newer snapshot. New JUnit cases for both also failed on the baseline. The same unchanged audit probe against this implementation reports **9 passed, 0 failed**. Rerun by compiling the audit probe and the chosen revision of `NavigationState.java` into a fresh directory with `javac --release 17 -d <output> <NavigationState.java> <NavigationAuditProbe.java>`, then run `java -cp <output> com.example.shop.ui.NavigationAuditProbe`.

`NavigationState.Entry` now owns the route plus Shop, directory and remote-scroll anchors. The eight-entry cap evicts the oldest entry as a whole; Back restores each retained entry. Exhausted history falls back to the latest Shop anchor and a subsequent Back exits via `finishAffinity()`. Active tab taps do nothing, including on category routes. Category navigation emits `APPLY_CATEGORY`; Back and other destination returns emit `RESTORE`. The former clears the query once, while the latter reuses a matching live Catalog controller and scroll when its data covers the anchor. A changed filter loads once. All Activity classes use `REORDER_TO_FRONT|SINGLE_TOP` so returning to an intermediate tab does not destroy its controller. The route-generation guard blocks stale hosts and intent generations from changing the model. Existing TaskScope cancellation and controller response guards remain in force.

Every Shop, directory, keyed remote-scroll and register-mode mutation advances snapshot revision. Older or equal-revision restored task snapshots cannot overwrite a newer accepted snapshot; live interaction closes restore. Saved entries have bounded keys, query, offsets and count. Current owned Activities capture their visible anchor on lifecycle save. Explore stores directory row and pixel offset; remote pages store scroll by page key and clamp after render. An in-flight restoration is not recaptured as zero during a rapid manifest update. Ordinary Account register selection survives rotation/tab return; explicit logout, expiry, pending/failed revocation and local reset clear it. Route state contains no password, token, loaded records or authentication POST.

Settings named swatches again show their six exact colors through the shared control factory, with safe text, essential outline, selected check and semantics. Shared buttons have visible disabled/focus backgrounds and readable labels. The four programmatic, host-bound controls have targeted `ViewConstructor` suppressions with justification; dependencies remain pinned. The parent online audit's dependency freshness advisory was on an unchanged pin and is not treated as a reason for a dependency update.

## Exact changed files

- Main UI (`android-boilerplate/app/src/main/java/com/example/shop/ui/`): `NavigationState.java`, `CatalogRoutePlan.java`, `AppNavigator.java`, `AppActivity.java`, `CatalogActivity.java`, `RemoteActivity.java`, `AuthActivity.java`, `SettingsActivity.java`, `ShopControls.java`, `ShopAppBar.java`, `ShopBottomNav.java`, `ProductImageView.java`.
- Resources: `android-boilerplate/app/src/main/res/values/strings.xml`, `android-boilerplate/app/src/main/res/drawable/ic_check.xml`.
- Tests: `android-boilerplate/app/src/test/java/com/example/shop/ui/NavigationStateTest.java`, `CatalogRoutePlanTest.java`; `android-boilerplate/app/src/androidTest/java/com/example/shop/ui/UiFoundationDeviceTest.java`.
- Deterministic device data: `docs/audit/fixtures/phase32r-device-screen.v2.json` (20 pages, including long `long-guide` and `about`; validated by the existing publisher CLI). Publish it only to an isolated gate database with `node server/tools/screens-cli.js publish --file docs/audit/fixtures/phase32r-device-screen.v2.json --db <isolated-db>` and serve that database to the debug app. The production manifest and original shared fixtures are unchanged.
- Documentation: `docs/architecture/ARCHITECTURE.md`, `docs/audit/REQUIREMENTS_MATRIX.md`, this report.

## Verification and open gates

| Check | Result |
|---|---|
| Unchanged audit navigation probe | Baseline 7/9, remediation 9/9 |
| Isolated Java 17 source/JUnit compilation of repository, model, presentation, update and selected UI sources/tests | 165/165 methods passed, including new nested-anchor, snapshot-order, command, cap/return and route-planner regressions |
| API-signature compilation of all app main Java against cached Android API, Glide, AndroidX and generated temporary resource stubs | Passed; this is not Gradle/aapt/APK compilation |
| API-signature compilation of `UiFoundationDeviceTest` with cached AndroidX test APIs | Passed; instrumentation was not executed |
| Node 20.20.0 `npm ci`, `npm test`, `npm audit --omit=dev` | 32/32 tests; zero production vulnerabilities |
| Live isolated Node/SQLite server to Java v2 publication/rollback and frozen v1 parser probes | Passed against temporary database; no user data changed |
| Existing publisher CLI validation of the prepared 20-page device fixture | Passed: v2/core-v1, 20 pages, 7,146 bytes |
| Local `gradlew.bat testDebugUnitTest --no-daemon` | Stopped before tasks on JDK 26: `Unsupported class file major version 70`; no Android SDK is installed |

The prepared device tests exercise named swatch rendering, disabled/focus states, real Catalog nested category/query/row and page-call counts, remote page/Settings/Account/product return, stale-host tap, one instance per destination class, ordinary register-mode recreation, and directory/page scroll recreation. The Catalog test requires the seeded Node 20 catalog reachable at the debug API URL; its `Edition` query matches seeded product titles. The long-scroll remote test uses the supplied isolated v2 fixture. These tests are **source compiled only**; there is no claim that device assertions pass. Online `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest`, minSdk/signature checks and an independent Phase 3.2-R review are the next gate. API24 and current-device instrumentation, physical Back, IME/insets, 100/130/200% text, TalkBack and actual rendered contrast remain separate. The local lint warning count is unknown until that gate.

F2 remains a Phase 3.3 account wording condition: `SIGNED_OUT`, an empty ledger, expiry and reset are local evidence only. Server sign-out confirmation requires an acknowledged revocation result for the relevant session(s). No server acknowledgement is inferred here. Stop before Phase 3.3.
