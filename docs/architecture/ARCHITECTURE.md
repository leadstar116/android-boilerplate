# Android architecture after Phase 2B.1

## Technology and ownership

The app remains Java, minSdk 24, a standalone Android application using Glide and local SQLite. The backend remains Node.js 20, Express and SQLite. Existing API routes, JSON shapes, database schema, user data, remote-screen schema and image behavior were not changed. `ShopApplication` owns one `AppServices` instance. `AppServices` constructs `ApiClient`, repositories, stores, theme preferences and a bounded I/O executor with explicit constructor dependencies. No DI framework is used.

```text
Activity (widgets and rendering)
  ├─ AppNavigator (native destinations and allowlisted remote actions)
  ├─ StateView / ProductAdapter (reusable rendering)
  ├─ Controller or ScreenLoader (presentation state, request identity)
  │    ├─ ScreenState: LOADING | CONTENT | EMPTY | ERROR | OFFLINE
  │    ├─ RequestTracker: duplicate/stale response control
  │    └─ PaginationState: cursor, loading, unique IDs, retry/end
  └─ TaskScope (Activity lifetime, main-thread callback, cancellation)
       └─ Repository → ApiClient / SQLite / encrypted preferences
```

## Screen contracts

`CatalogController` owns query/category filters, pagination, category cache/refresh ordering and result states. The Activity owns its Spinner, search debounce, RecyclerView and rendering. `ScreenLoader` handles a single resource key, retains content only for refreshes of that key, and is used by product detail. `AuthController` owns explicit account states: saved sessions are unverified until `/auth/me` succeeds; expiry, offline verification, server errors, local storage errors and failed remote revocation have distinct outcomes. `RemoteController` starts cache and refresh independently, ignores a late cache result after a successful refresh, and retains cached content on refresh failure. Controllers receive small `Port` interfaces and can be tested with fake sources without an Activity. Models remain independent of UI widgets.

Every async operation is submitted through `TaskScope.call`. It runs on the application I/O executor, returns a `Cancellable`, and delivers success/failure on the main thread while the Activity is alive. Each controller uses `RequestTracker` to keep one active request per purpose. An identical in-flight request is ignored; a replacement cancels the old work; responses with an old ticket are discarded. Activity `onDestroy` closes its controller before `TaskScope`, cancelling outstanding requests and callbacks. Cancellation uses `Future.cancel(true)`; a blocking `HttpURLConnection` may still run until its existing timeout, so stale-result suppression remains necessary.

`PaginationState` owns the next cursor, loading/failure/end flags and ID-based duplicate suppression. It stops on any repeated cursor, including nonconsecutive cycles, and on empty or duplicate-only pages. Its read-only list view avoids a full copy per page; callers use it on the presentation thread. `ProductAdapter` retains stable IDs and uses range insert/remove/change notifications instead of full-list invalidation. Appending a page inserts only new rows, without rescanning all prior products. Search changes cancel the old page immediately, wait for the existing 300 ms debounce, and then start a new filter request. Category cache is shown before a server refresh. Catalog scroll state is saved and more pages are loaded as needed before restoring a position after Activity recreation. The existing SQLite category merge and remote manifest cache are untouched.

`ScreenState<T>` carries an optional previous value during loading, error or offline state. `FailureKind` treats transport `IOException` as offline and HTTP `ApiException` as error. `StateView` supplies a consistent message/retry affordance for catalog, detail and remote pages. Account forms use `AuthState` so an unverified saved session cannot be rendered as signed in. `AuthRepository` distinguishes local storage failures from server revocation failures; local sign-out is committed before a remote request, and an in-memory retry can attempt revocation again while the process remains alive. The encrypted preference key and token format are unchanged. All fixed user-facing Activity text is in `res/values/strings.xml`. Server-provided product and remote-page text remains data.

`ThemeTokens` owns shared colors, spacing minimums, contrast selection and predefined accent values. `ThemePreferences` remains the single preference source and still uses the existing `appearance/accent` key; a small `Store` interface permits isolated preference tests. `AppActivity` applies the shared tokens and recreates on accent changes. This phase does not redesign the visual system.

## Adding screens without repeated infrastructure

For a native screen, add a Java Activity for rendering, a `ScreenLoader` or small controller for transitions, and a repository method behind a `Port`. Submit work with `TaskScope.call`, use `ScreenState` and `StateView` for standard states, and add destinations to `AppNavigator`. Put fixed copy in string resources and shared colors in `ThemeTokens`. Reuse `PaginationState` for lists. Existing remote pages continue to use the installed renderer and `RemoteController`; new native behavior still requires an APK update.

This structure removes repeated request/cancellation, pagination, state, navigation and theme logic from new screens. It does not promise that 100 screens are already implemented or device-verified. Feature-specific rendering and accessibility still need design review, and the current `AppActivity` UI helpers are a modest shared base rather than a deep inheritance hierarchy.

## Verification boundary and deferred work

Node 20 backend tests and isolated Java presentation tests passed locally. No Android APK was built locally, per the Phase 2B.1 and remediation instructions. Android compilation, API 24 behavior, orientation, lifecycle stress, Glide scrolling and end-to-end flows await online/device verification. Database migrations, remote configuration protocol changes and UI redesign are outside this phase. The Phase 1 audit was available; no Phase 2A report was present in the repository at implementation time.
