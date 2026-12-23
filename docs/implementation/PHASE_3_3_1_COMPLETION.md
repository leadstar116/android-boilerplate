# Phase 3.3.1 — native Catalog and Product Detail

Baseline: clean `master` at `c05aab7f7160fc37a032bb612419da2d86ee834f`. The independent Phase 3.2-R ZIP audit passed its host build, 165 JVM methods and lint with 0 errors/8 warnings, while device execution stayed open. Its F1–F3 lifecycle/category findings were handled before the screen work. F4 Account mode reset remains for Phase 3.3.2. This phase changes only Catalog/Detail presentation and narrow shared glue/tests; no backend feature, schema, protocol, dependency, auth, Settings or Explore/Remote body changed.

## Decisions and behavior

- **F1:** `CatalogAnchorCoordinator` retains the desired query, category, row and pixel offset through skeleton, slow pages, rotation and route departure. It clears only after matching rows are visibly positioned. It requests the next existing cursor when the target is beyond loaded rows, and clamps once when a terminal response is shorter. A matching live filter with a loaded row scrolls directly without a first-page request or full-list resubmit. `CatalogController.replay()` provides a current state without a network call when more rows are required. Existing request generations, duplicate suppression and append retry semantics remain.
- **F2:** A newly created MAIN/LAUNCHER Catalog Activity without saved state resets a surviving route/history to a Shop root, retains the last Shop filter anchor and gains route ownership. Saved-state recreation and an existing task's `onNewIntent` do not reset it. No user data or cache is cleared. Actual task-removal behavior still needs an isolated-profile device test.
- **F3:** `CatalogCategoryPolicy` distinguishes a provisional cache miss from authoritative removal. The former displays an unverified selected chip and a separate refresh status/retry; the latter selects All, updates the Shop anchor and product filter once. A known-absent category command does not send a request for that ID. Explicit commands clear query; restoration retains it.
- Catalog uses native visible search/filter labels, server-ordered horizontal chips, selected check/semantics, clear-query and clear-all. Product and category retries are independent. Typing cancels the old page generation immediately, shows matching skeleton instead of old-filter rows, debounces 300 ms, and IME Search starts immediately. The adapter retains stable IDs/granular updates, 88dp Glide thumbnails, 106dp minimum rows with growing text. Model prices are formatted once on parse, avoiding per-bind formatter creation. The current seeded category images remain; no concept art or invented commerce fields were added.
- Detail uses one measured 1.28:1 media View for skeleton, loaded image and image failure bounds. Glide requests clear on recycle/destroy and repeated same-image binds are skipped. A 404 clears any retained product and displays unavailable without retry. Offline/transient errors keep typed retry; another product key clears old content before loading. The native body presents only real title, category, price and description, with scrollable long text. Catalog or remote parent Back remains the existing route model.

## Exact changed files

- Main UI: `android-boilerplate/app/src/main/java/com/example/shop/ui/AppActivity.java`, `CatalogActivity.java`, `CatalogAnchorCoordinator.java`, `CatalogCategoryPolicy.java`, `NavigationState.java`, `ProductAdapter.java`, `ProductDetailActivity.java`, `ProductImageView.java`, `ShopControls.java`.
- Presentation/model: `android-boilerplate/app/src/main/java/com/example/shop/presentation/CatalogController.java`, `ScreenLoader.java`, `ScreenState.java`; `android-boilerplate/app/src/main/java/com/example/shop/model/Product.java`.
- Resource: `android-boilerplate/app/src/main/res/values/strings.xml`.
- JVM tests: `android-boilerplate/app/src/test/java/com/example/shop/presentation/CatalogControllerTest.java`, `android-boilerplate/app/src/test/java/com/example/shop/ui/NavigationStateTest.java`, `CatalogAnchorCoordinatorTest.java`, `CatalogCategoryPolicyTest.java`; `android-boilerplate/app/src/test/java/com/example/shop/network/ScreenLoaderHttpTest.java`.
- Device test sources: `android-boilerplate/app/src/androidTest/java/com/example/shop/ui/UiFoundationDeviceTest.java`, `CatalogDetailDeviceTest.java`.
- Backend test only: `server/test/api.test.js` pins the real seed examples and category order. Existing server code and original shared fixture bytes are unchanged.
- Stress fixture generator: `scripts/fixtures/phase331-large-catalog.js` creates a new temporary SQLite database with 10,120 deterministic products using the unchanged schema/seed; it refuses to use the production database path because it chooses a fresh OS temp directory itself.
- Documentation: `docs/architecture/ARCHITECTURE.md`, `docs/audit/REQUIREMENTS_MATRIX.md`, this report.

## Verification performed

| Check | Result |
|---|---|
| Unchanged independent `NavigationAuditProbe` and `FoundationAuditProbe` from Phase 3.2-R audit ZIP | 9/9 and 12/12 passed |
| Unchanged independent `ThemeAuditProbe` | 100,000 seeded RGBs passed; minimum foreground 4.5826:1, outline 3.0000:1, safe ink 4.5001:1 |
| Isolated Java 17/JUnit source compilation and run of all applicable model, presentation, data, network and update tests | 172/172 passed, preserving prior 165 |
| API-signature compilation of all app Java and the Catalog/Detail/Foundation instrumentation sources against cached Android API/Glide/AndroidX jars and generated temporary resources | Passed; does not verify Gradle, aapt, APK or Android runtime |
| Node 20.20.0 `npm ci`, full backend test suite | 33/33 passed (32 baseline plus seeded Catalog example) |
| `npm audit --omit=dev` | 0 vulnerabilities |
| Isolated live Node/SQLite plus HTTP category full/conditional and `mug`+category 2 filter | Passed; IDs 6, 38, 70, 102 |
| Temporary large-catalog fixture generation | Passed; 10,120 products in a new OS temp SQLite database, no performance timing |
| Isolated Java client against live v2 publish/higher-generation rollback and frozen legacy v1 baseline/304/publish | Both passed; only temporary SQLite database changed |
| Local `gradlew.bat testDebugUnitTest --no-daemon` | Failed before tasks on installed JDK 26: `Unsupported class file major version 70` |

The prepared device tests assert real seeded first IDs 1–3, server category labels/order, filtered IDs and clear actions; deep row 60/-8 restoration after immediate recreation; fresh launcher route ownership; hero aspect/loaded geometry; 404 removal of stale product; and a deterministic **render-only** offline retry state. The existing Foundation device test now checks chips in place of the former spinner and retains its nested route assertions. These instrumentation sources were compiled against cached APIs but **not executed**. Offline render injection verifies the View state only; it does not prove real socket/offline classification. The online gate must run `assembleDebug`, `testDebugUnitTest`, `assembleDebugAndroidTest`, `lintDebug`, signature/minSdk checks and independent probes, followed by actual API24/current-device instrumentation. No APK or test APK was built locally.

## Device and performance gate still open

Run an isolated test profile with the seeded Node 20 backend. At 320×844, 390×844, 470×844 portrait and 640×390 landscape dp, check 100%, 130% and 200% font, three-button/gesture bars, IME Search/clear, 48dp actions, TalkBack order and announcements, exact accent contrast (bright yellow/black/white), long title/description growth, image failure, empty/append/terminal/offline/category-refresh states, physical Back from Catalog and Remote origins, and rotation/departure during a delayed page. Use an isolated proxy or fixture server to hold and fail specific page/image requests; record actual request counts and visible row/pixel offset. A task-removal test may remove only the disposable test task/profile, never user data.

For the stress run, generate the **scratch SQLite database** with `node scripts/fixtures/phase331-large-catalog.js` and serve its printed path through `DB_PATH`, without pointing a production process at it. It contains 10,000 additional products plus the 120 seed records. Page through it rapidly with filter switches and 20 Catalog→Detail→Back cycles while an isolated image server alternates slow/failing responses. Record device/API/refresh rate, product/page count, `gfxinfo` frame durations, main-thread input/navigation latency and post-GC heap/retained Activity/image counts before/after cycles. Targets are ≥95% frames within that device's refresh budget, no common input/navigation block over 100 ms and no steadily growing retained heap. **No timing, heap or device result was measured locally.** Baseline lint was 8 warnings; current lint delta is unknown until the online gate.

The approved design is followed with native Views and existing category illustrations. The only layout adaptation is a responsive Catalog gutter (14/19/16dp for narrow/390/wide widths) and content growth at large type rather than fixed mockup pixel heights. Phase 3.3.2 Account/Auth and later Settings/Explore body work are outside this commit. Stop at the independent Phase 3.3.1 gate.
