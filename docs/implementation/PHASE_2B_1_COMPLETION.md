# Phase 2B.1 — Core Architecture Foundation

**Status:** implementation committed for online architecture verification. Local APK compilation and Android runtime checks were intentionally not performed. Do not begin migrations, remote-config protocol changes or UI redesign until that gate passes.

## Changes

- Added application-owned `AppServices` with explicit repository/store construction and a bounded executor; `ShopApplication` exposes it through one getter.
- Added pure Java `ScreenState`, `RequestTracker`, `PaginationState`, `ScreenLoader`, `CatalogController`, `AuthController`, `RemoteController` and `FailureKind`.
- Refactored catalog, product detail, account and remote Activities to delegate data flow to controllers/loaders and render shared states. Settings uses centralized theme values.
- Added `TaskScope.call` for lifecycle-scoped work; cancellation and stale response checks cover replaced and destroyed screens.
- Added `StateView` for loading, empty, error and offline feedback; added `AppNavigator` for typed native and remote destinations.
- Replaced catalog adapter full-list invalidations with range notifications and stable-ID updates. Existing Glide use remains.
- Moved fixed UI strings into Android resources and centralized colors, spacing, contrast and predefined accents in `ThemeTokens`. Existing preference key and API contracts remain intact.

## Changed files

| Area | Files |
|---|---|
| Dependency/theme | `ShopApplication.java`, `AppServices.java`, `data/ThemePreferences.java`, `data/ThemeTokens.java` |
| Presentation | `presentation/Cancellable.java`, `ScreenState.java`, `RequestTracker.java`, `PaginationState.java`, `FailureKind.java`, `ScreenLoader.java`, `CatalogController.java`, `AuthController.java`, `RemoteController.java` |
| Android UI | `ui/AppActivity.java`, `TaskScope.java`, `StateView.java`, `AppNavigator.java`, `CatalogActivity.java`, `ProductAdapter.java`, `ProductDetailActivity.java`, `AuthActivity.java`, `SettingsActivity.java`, `RemoteActivity.java`, `res/values/strings.xml` |
| Tests | `presentation/RequestTrackerTest.java`, `PaginationStateTest.java`, `ScreenLoaderTest.java`, `CatalogControllerTest.java`, `RemoteControllerTest.java`, `data/ThemePreferencesTest.java`, `server/test/api.test.js` |
| Documentation | `docs/architecture/ARCHITECTURE.md`, `docs/implementation/PHASE_2B_1_COMPLETION.md`, `docs/audit/REQUIREMENTS_MATRIX.md` |

Android paths above are under `android-boilerplate/app/src/main/java/com/example/shop/` except test files (under `app/src/test/java/com/example/shop/`) and `res/values/strings.xml` (under `app/src/main`).

## Verification performed

| Check | Result | Limit |
|---|---|---|
| Node 20.20.0 `npm test` | **9/9 pass** | In-memory SQLite API integration; added response-shape contract test. |
| Plain Java 17-target JUnit presentation classes | **10/10 pass** | Compiled with `javac --release 17` and JUnit 4.13.2; excludes Android widget code. |
| Theme preference logic JUnit with temporary Android type stubs | **1/1 pass** | Verifies default, persisted opaque color, contrast and immutable swatch list; not Android SharedPreferences runtime. |
| XML string resource parsing/reference check | **Pass** | 65 string resources; no unresolved `R.string` references in Java source. |
| `git diff --check` | **Pass** | Whitespace check only. |
| Gradle/Android APK/API 24/device | **Not run** | User explicitly reserved APK compilation and independent verification for online after push. |

## Remaining limitations and verification gate

Online verification must compile Android sources and run Android unit tests, then install a resulting APK on API 24 and a current device/emulator. Exercise catalog paging/search/category cache, detail and back navigation, login/register/logout/session persistence, theme changes, and remote cached/updated/offline pages. Stress rapid search and screen destruction to check cancellations, stale results, RecyclerView updates and Glide images. The current HTTP client still relies on timeout/interruption for socket cancellation. Architecture alone does not establish 50–100-screen usability, performance or visual quality. Phase 1 data integrity, migration and remote compatibility gaps remain deferred as instructed.
