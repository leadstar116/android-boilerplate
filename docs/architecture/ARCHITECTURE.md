# Android architecture through Phase 2B.2

## Technology and ownership

The app remains Java, minSdk 24, a standalone Android application using Glide and local SQLite. The backend remains Node.js 20, Express and SQLite. API routes, JSON shapes, user data, remote-screen schema and image behavior remain intact. Phase 2B.2 versions the existing SQLite schemas without replacing their data. `ShopApplication` owns one `AppServices` instance. `AppServices` constructs `ApiClient`, repositories, stores, theme preferences and a bounded I/O executor with explicit constructor dependencies. No DI framework is used.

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

`PaginationState` owns the next cursor, loading/failure/end flags and ID-based duplicate suppression. It stops on any repeated cursor, including nonconsecutive cycles, and on empty or duplicate-only pages. Its read-only list view avoids a full copy per page; callers use it on the presentation thread. `ProductAdapter` retains stable IDs and uses range insert/remove/change notifications instead of full-list invalidation. Appending a page inserts only new rows, without rescanning all prior products. Search changes cancel the old page immediately, wait for the existing 300 ms debounce, and then start a new filter request. Category cache is shown before a server refresh. Catalog scroll state is saved and more pages are loaded as needed before restoring a position after Activity recreation. The remote manifest cache is unchanged; Phase 2B.2 category merge is described below.

`ScreenState<T>` carries an optional previous value during loading, error or offline state. `FailureKind` treats transport `IOException` as offline and HTTP `ApiException` as error. `StateView` supplies a consistent message/retry affordance for catalog, detail and remote pages. Account forms use `AuthState` so an unverified saved session cannot be rendered as signed in. `AuthRepository` distinguishes local storage failures from server revocation failures; local sign-out is committed before a remote request, and an in-memory retry can attempt revocation again while the process remains alive. The encrypted preference key and token format are unchanged. All fixed user-facing Activity text is in `res/values/strings.xml`. Server-provided product and remote-page text remains data.

`ThemeTokens` owns shared colors, spacing minimums, contrast selection and predefined accent values. `ThemePreferences` remains the single preference source and still uses the existing `appearance/accent` key; a small `Store` interface permits isolated preference tests. `AppActivity` applies the shared tokens and recreates on accent changes. This phase does not redesign the visual system.

## Adding screens without repeated infrastructure

For a native screen, add a Java Activity for rendering, a `ScreenLoader` or small controller for transitions, and a repository method behind a `Port`. Submit work with `TaskScope.call`, use `ScreenState` and `StateView` for standard states, and add destinations to `AppNavigator`. Put fixed copy in string resources and shared colors in `ThemeTokens`. Reuse `PaginationState` for lists. Existing remote pages continue to use the installed renderer and `RemoteController`; new native behavior still requires an APK update.

This structure removes repeated request/cancellation, pagination, state, navigation and theme logic from new screens. It does not promise that 100 screens are already implemented or device-verified. Feature-specific rendering and accessibility still need design review, and the current `AppActivity` UI helpers are a modest shared base rather than a deep inheritance hierarchy.

## Phase 2B.2 category consistency and migrations

The category hash contract is version 1: a record digest is lowercase SHA-256 of UTF-8 `JSON.stringify([id,title,sortOrder])`; a snapshot digest is lowercase SHA-256 of UTF-8 `JSON.stringify([recordHash,...])` ordered by ascending `sortOrder`, then `id`. An empty complete snapshot hashes `[]`. Java `CategoryHashV1` writes these bytes directly and does not rely on Android JSON serialization. Both Java and Node tests consume the unchanged original `category-hash-v1-vectors.json`; extended fixtures cover Unicode, escaping, ties, bounds and rejected payloads. IDs are positive JavaScript safe integers, orders are signed 32-bit integers, and titles are 1–200 UTF-16 code units without unpaired surrogates. No Unicode normalization or case folding occurs.

`CategorySnapshotValidator` requires the exact API v1 fields, strict types, per-record digests, unique IDs, correct order and the complete snapshot digest before any cache write. An `unchanged` response is valid only when its hash equals the conditional hash sent from a trusted local cache and it carries no categories. `CategoryStore.trustedHash()` recomputes record and snapshot digests from actual SQLite rows and checks both metadata keys. A missing, stale or corrupted marker makes the next request unconditional. If the cache becomes untrusted while an unchanged response is in flight, `CategorySynchronizer` performs one full repair request. A network or validation failure leaves rows and metadata in place, but invalid retained rows remain unverified. A verified empty complete snapshot may delete all categories.

`CategoryStore` schema v2 retains the v1 `categories` and `meta` tables and adds `categories_order_idx(sort_order,id)`. Its explicit v1→v2 `SQLiteOpenHelper.onUpgrade` runs in the helper's transaction, preserves category rows and unrelated metadata, and removes only the old category hash markers. Fresh and upgraded schemas match. Unknown upgrades/downgrades throw, leaving the file for diagnosis. A verified merge compares actual row values, updates only changed rows, deletes only IDs absent from a complete verified snapshot and writes markers in one SQLite transaction. A true no-op writes neither rows nor metadata. The store is synchronized across its public operations; callers run it on the existing bounded I/O executor, outside the UI thread. SQLite WAL allows readers alongside a writer, while the transaction makes row and marker changes atomic.

The Node server's unversioned v0 schema is identified by its complete schema signature, not by an optimistic `CREATE TABLE IF NOT EXISTS` pass. Migration to v1 validates that signature, creates the checksum ledger, sets `PRAGMA user_version=1`, and verifies integrity and foreign keys within one transaction. Fresh and existing databases converge to the same schema; repeated open checks the ledger and signature. Unknown, altered and future schemas fail. Existing category, product, user, password, session and metadata records are retained; `seed` keeps its prior marker behavior. WAL is enabled after a successful migration. The API v1 category response and conditional request shape are unchanged. SHA-256 detects consistency errors and is not server authentication; production traffic still requires HTTPS.

## Verification boundary and deferred work

Phase 2B.2 Node and isolated JVM tests are recorded in [the completion report](../implementation/PHASE_2B_2_COMPLETION.md). Android database instrumentation is prepared for API 24 and a current device but has not been run locally; neither APK compilation nor runtime behavior is claimed here. Android compilation, orientation, lifecycle stress, Glide scrolling and end-to-end flows await online/device verification. Remote configuration protocol changes and UI redesign remain outside this phase. The Phase 1 audit was available; no Phase 2A report was present in the repository at implementation time.
