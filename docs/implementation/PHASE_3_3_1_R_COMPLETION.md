# Phase 3.3.1-R completion

Baseline: `dd8fe70729e8fd58ec5fb3b049df845a90494619` on `master`. Scope is the four focused Catalog and Detail findings in the independent `Android_Phase331_Audit_dd8fe70.zip`. The online baseline packaged app and test APKs, passed 172 Android JVM tests and 33 backend tests, and reported zero lint errors with eight existing warnings. It had no device execution. The audit's untouched host probes reproduced Catalog replay at 12/15 and Detail retained data at 0/2; the anchor and compact viewport findings came from source review.

## Corrections

- **R1, Catalog replay:** `CatalogController` retains the displayed kind, typed failure, append context and page availability as small metadata. Replay uses the live pagination rows without a network call or a second full-list copy. Pending search emits loading with no stale rows. Same-filter terminal or failed results remain stable until explicit retry or refresh; append retry keeps its cursor and duplicate suppression.
- **R2, anchor:** `CatalogAnchorCoordinator` issues revision and page-generation tickets tied to product ID, row and requested offset. `CatalogActivity` completes only a visible, measured product holder on the owned Shop route while the matching content generation is active. A successful terminal page may settle at its physical end. Failed or loading pages retain the desired anchor; user scroll and filter changes supersede it. Hidden Catalog callbacks cannot write the shared Shop anchor or category reset.
- **R3, Detail:** `ScreenLoader` clears retained same-key data on a confirmed HTTP 404 before emitting error. Transient failures keep last-known content. A later load of the missing key begins without the removed product.
- **R4, compact Catalog:** filters live in a bounded scroll panel with a reachable toggle in compact height; the product list keeps the remaining weighted viewport. The bottom navigation hides while the compact panel is open. Loading, empty, error, retry and end status use a recyclable RecyclerView footer with a stable ID, leaving product indices and granular notifications intact. Normal-height presentation retains visible filters.

No backend executable, database schema, shared hash fixture, dependency, authentication flow, remote wire protocol, or approved visual assets changed. The prior Account mode reset finding remains for Phase 3.3.2.

## Changed files

| Area | Files |
|---|---|
| Presentation | `android-boilerplate/app/src/main/java/com/example/shop/presentation/{CatalogController,ScreenLoader}.java` |
| Native UI | `android-boilerplate/app/src/main/java/com/example/shop/ui/{AppActivity,CatalogActivity,CatalogAnchorCoordinator,ProductAdapter}.java`, `android-boilerplate/app/src/main/res/values/strings.xml` |
| Regression tests | `android-boilerplate/app/src/test/java/com/example/shop/{network/ScreenLoaderHttpTest,presentation/CatalogControllerTest,ui/CatalogAnchorCoordinatorTest}.java`, `android-boilerplate/app/src/androidTest/java/com/example/shop/ui/CatalogDetailDeviceTest.java` |
| Documentation | `docs/architecture/ARCHITECTURE.md`, `docs/audit/REQUIREMENTS_MATRIX.md`, this report |

## Verification actually performed

- Reproduced the untouched audit probes against the baseline: Catalog 12/15, Detail 0/2. Against remediation: Catalog 15/15, Detail 2/2. Earlier untouched navigation probes remain 9/9 and 12/12; the 100,000-color contrast probe passed.
- Isolated Java 17 compilation and JUnit execution of applicable pure-Java app and test sources: 176/176 tests pass, including the new state, ticket and 404 regressions. App Java and prepared instrumentation sources also passed an isolated Android/AndroidX/Glide API-signature compile. This is neither Gradle packaging nor device verification.
- Node 20.20: `npm ci`, all 33 backend tests, `npm audit --omit=dev --audit-level=low` with zero findings. Scratch 10,120-product SQLite fixture returned 10,120 distinct IDs across 506 real HTTP pages; seeded category full/conditional and category-filter calls passed. Live v2 publication/rollback and frozen v1 compatibility probes passed. The scratch server was stopped; the application database was untouched.
- An interim `npm test` accidentally used the shell's Node 24 binary and failed to load the `better-sqlite3` native binary installed for Node 20 (`NODE_MODULE_VERSION` mismatch). Running the suite explicitly under Node 20 passed 33/33. This was a local toolchain mismatch; backend source did not change.
- Local `testDebugUnitTest` stopped before Gradle tasks under installed JDK 26 with `Unsupported class file major version 70`. No APK or test APK was built locally. Current lint count and Android runtime measurements were not obtained locally.

## Independent gate and remaining limits

The online gate should run `assembleDebug`, `testDebugUnitTest`, `assembleDebugAndroidTest` and `lintDebug`, then execute the prepared tests on API 24 and current Android. Device checks still need slow first/append pages, injected offline/timeout and retry, leave/return/rotation, hidden Catalog callbacks, Detail 404/reload, compact 640×390dp at 200% text, IME/insets/navigation modes, TalkBack focus and 48dp actions. A 10,120-product/20-cycle frame and post-GC heap run is needed for the prior performance target; backend paging establishes data behavior only. The eight lint warnings are the independent baseline count, not a claim about this change.
