# Phase 2B.1-R — architecture remediation

**Base:** `36bd918` on `master`. **Scope:** corrections from the independent online architecture audit. The app remains Java/minSdk 24 with SQLite, Glide and Repository–Model–View; the Node 20/Express/SQLite backend, API contracts, database schema, remote configuration protocol and UI design were not changed. No APK was built locally.

## Defects and corrections

| Finding | Correction | Regression evidence |
|---|---|---|
| Failed verification could display “Signed in” | Added `AuthState` with VALID, UNVERIFIED, EXPIRED, OFFLINE, ERROR and storage/revocation states. `AuthActivity` uses “Signed in” only for VALID. Saved sessions remain UNVERIFIED until `/auth/me` succeeds; safe resource strings and retry actions cover failures. | Authentication regression failed before correction; controller tests now cover offline, error, expiry, valid and retry transitions. |
| Local storage failures were conflated with missing/expired sessions and remote sign-out failure | `SessionAccess.Read` distinguishes missing/present/expired. `SessionStore` retains encrypted data on read failure, checks synchronous clears, and reports failure. `AuthRepository` exposes `LocalStorageFailure` separately from `Logout.REVOCATION_FAILED`; local logout commits before server revocation. Failed revocation can be retried from memory while the process lives. | Repository tests cover unauthorized/expiry, offline preservation, read/save/clear failures, revocation failure and retry. |
| `ScreenLoader` showed resource A while loading resource B | Retained data is tied to `currentKey`. Same-key refresh preserves content; switching keys clears it before loading or error rendering. | Key-switch regression failed before correction; now passes. |
| Pagination could loop through nonconsecutive cursors and no-progress pages | Track all returned cursors and stop on any cycle, empty page or duplicate-only page. Keep retry flags and ID suppression. | Cursor/no-progress regression failed before correction; now passes. |
| Cancellation callback could complete an obsolete ticket | `RequestTracker` publishes the replacement/removes the old entry before calling cancellation, and invokes cancellation outside its lock. Late callbacks remain stale; close invalidates all tickets first. | Synchronous callback regression failed before correction; now passes. |
| Late cached remote manifest could replace fresh content | Cache and refresh start independently; cache is accepted only while no fresher result exists. Failed refresh uses last-known-good content, including a cache that arrives later. | Fresh-before-cache regression failed before correction; both success and failure orderings now pass. |
| Pagination copied/scanned the entire catalog on each page | `PaginationState.items()` returns a read-only live view. The catalog Activity uses the append signal to pass only new rows to `ProductAdapter.append`, which emits range insertions and keeps stable IDs. | Repeated-view identity regression failed before correction; pagination/controller tests pass. |
| Catalog position was lost after Activity recreation | Save RecyclerView layout state and target index; fetch additional cursor pages until the target row is available or pagination ends, then restore. Pending restoration is cleared when search/filter changes. | Pure Java restoration decision test passes; device restoration remains unverified. |

## Verification

The six new regression assertions were run against the pre-fix presentation code: **14 tests, 6 failures**, matching authentication, keyed content, cursor cycle, cancellation callback, delayed cache and full-list copy defects. After corrections, the isolated Java 17-target suite passed **27/27** tests, including repository and scroll-restoration tests. Theme preference logic passed **1/1** with temporary Android type stubs. Node.js **20.20.0** backend integration tests passed **9/9**. Android string XML parsed with no unresolved `R.string` references. `git diff --check` passed.

These are isolated source/JVM and backend checks. **Android compilation, lint, APK installation, API 24 behavior and device workflows were not run locally** and remain the independent online verification gate. The `@SuppressLint("ApplySharedPref")` annotations on encrypted-session save/clear document why synchronous `commit()` is retained; `apply()` would weaken the persistence guarantee.

## Changed files

- Authentication: `data/AuthRepository.java`, `data/SessionAccess.java`, `data/SessionStore.java`, `presentation/AuthController.java`, `presentation/AuthState.java`, `ui/AuthActivity.java`, `res/values/strings.xml`.
- State, paging, lifecycle and remote flow: `presentation/RequestTracker.java`, `ScreenLoader.java`, `PaginationState.java`, `RemoteController.java`, `ScrollRestoration.java`, `ui/CatalogActivity.java`, `ui/ProductAdapter.java`.
- Regression tests: `data/AuthRepositoryTest.java`, `presentation/AuthControllerTest.java`, `RequestTrackerTest.java`, `ScreenLoaderTest.java`, `PaginationStateTest.java`, `RemoteControllerTest.java`, `ScrollRestorationTest.java`.
- Documentation: this record, `docs/architecture/ARCHITECTURE.md`, and `docs/audit/REQUIREMENTS_MATRIX.md`.

Android source/test paths above are under `android-boilerplate/app/src/main/java/com/example/shop/` and `android-boilerplate/app/src/test/java/com/example/shop/` respectively.

## Remaining limitations and online gate

The HTTP client still relies on interruption plus its configured timeout for blocking sockets; stale callbacks are rejected even if cancellation is delayed. Pending server token revocations are held only in process memory after local logout, so a process death can prevent retry; the server still expires tokens. Catalog scroll restoration and RecyclerView range notifications need API 24/current-device testing under rotation, process recreation, rapid search and long paging. Encrypted session behavior must be checked on a real Android Keystore, including expiry, corrupt storage, offline verification, failed logout and restart. Lint and Android resource compilation remain online checks. Do not proceed to migrations, remote protocol changes or visual redesign until this gate passes.
