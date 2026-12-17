# Phase 1 implementation audit

**Date:** 2026-12-17. **Scope:** `android-boilerplate/` and `server/`. This is an audit of the current starter, not a production certification. No application features or architecture were changed. See [requirements matrix](REQUIREMENTS_MATRIX.md) for every requirement, its source, evidence, result, issue, priority and acceptance criterion.

## Executive summary

The backend is a working demo API under Node 20: dependency installation and all eight integration tests passed. Android has source implementations for catalog, category cache, authentication, settings, images and remote pages, but there is no device or emulator evidence for those flows. The demo uses four reused category illustrations for 120 products; it does not yet meet the requested premium visual standard. The remote system can add and edit **logical pages composed of four installed native block types** and navigate through an allowlist. New Java Activities, native component types, permissions, or SDK integrations require a newly signed APK.

The largest risks are absent Android runtime verification, weak category payload integrity checking, no SQLite migration path, incomplete remote-config compatibility/rollback operations, and unmeasured performance and accessibility. The release API URL defaults to a nonfunctional placeholder; a signed production APK and production deployment are outside demonstrated scope.

## Verification executed

| Check | Result | Evidence and limit |
|---|---|---|
| Backend Node version | **PASS** | Installed and invoked Node `v20.20.0` through a process-local PATH; system default is Node 24.24.0. |
| Backend dependencies | **PASS** | `npm ci`: 114 packages added, 0 npm advisories reported at run time. This is not a security certification. |
| Backend integration | **PASS** | `npm test`: 8/8 passed, including pagination of 120 unique IDs, categories/hash, login/logout/expiry and ETag update. Total suite 6.9 seconds. |
| Android Gradle build/unit tests/APK | **BLOCKED** | `gradlew.bat :app:assembleDebug :app:testDebugUnitTest --no-daemon` failed after 4m 5s during build-script semantic analysis: `Unsupported class file major version 70`. The machine's JDK is 26; Gradle 8.9/AGP 8.7.3 require a supported JDK, such as the project's documented JDK 17. Compilation, tests and APK generation never started. |
| Device/emulator/API 24 | **BLOCKED** | `adb` unavailable in PATH; no Android SDK discovered in standard local location. No screenshots or runtime metrics captured. |
| API-to-Android workflows | **NOT VERIFIED** | Backend test server is in-process; Android client was not connected to it. |

The backend test suite tests an in-memory database and ephemeral localhost HTTP server. It does not prove persistence across server restarts, load behavior, reverse proxy/TLS operation, or Android integration. Prior `docs/VALIDATION.md` records earlier standalone Java/JUnit checks; this audit does not treat those as fresh Gradle or device results.

## High-priority findings

1. **P1 — Android remains unverified at the target runtime.** `minSdk 24` and `com.android.application` are configured, but the required API 24 install, launch, screenshots and interaction tests have not run. Build, test and APK results must be taken from the current Gradle run, not inferred from `README.md`.
2. **P1 — Category sync does not verify content against the advertised hashes.** `Category.fromJson` checks hash syntax, while `CatalogRepository.refreshCategories` and `CategoryStore.merge` trust the server-provided snapshot and record hashes. A syntactically valid but inconsistent response can commit changed or missing rows. Recompute SHA-256 for records and ordered snapshot before the transaction; add corrupted-payload and rollback tests.
3. **P1 — Visual quality and accessibility are source-only.** All screens use programmatically built layouts, generic imagery and largely fixed dimensions. There are no screenshots, contrast measurements, small-screen/landscape checks, or accessibility tests. A design-system proposal precedes redesign in `UI_UX_AUDIT.md`.
4. **P1 — Remote-config compatibility and rollback are operationally thin.** Schema 1 rejects unknown blocks, but the server has one unversioned endpoint and a mutable JSON file. A new schema can strand older APKs, and rollback means manually replacing the file. Preserve versioned, compatible manifests and publish atomically.
5. **P1 — Android SQLite migration is deliberately unimplemented.** `CategoryStore.onUpgrade` throws. Any later schema increment will crash on upgrade until a migration is added.
6. **P1 — Image invalidation is undocumented in code.** Glide uses the image URL as cache identity; changing bytes under an existing path can leave old cached images. Version asset paths or add signatures.

## Functional conclusions

Backend pagination, search, credential endpoints and screen ETag behavior have automated integration proof. Android catalog loading, the category SQLite transaction, encrypted session persistence, theme persistence, Glide behavior and remote rendering are only supported by source inspection and earlier isolated tests. `CatalogActivity` offers a 300 ms debounce and generation guard. Scroll position is naturally retained while the original Activity stays alive; explicit RecyclerView state restoration across Activity destruction is absent. Offline catalog products and product details are not cached. Login/logout can work offline locally, but an offline logout cannot revoke the remote token until the server is reached or the seven-day expiry occurs.

## Remote update boundary

`GET /api/v1/screens` serves a JSON manifest with schema version and revision. The Android `ScreenManifest` parser limits size, pages, blocks and IDs, and permits `heading`, `text`, `image`, `button` blocks. Allowed actions are `screen`, `catalog`, `product`, `settings`, and `account`; image paths are limited to same-origin `/images/`. `ScreenRepository` validates before committing JSON plus ETag and `RemoteActivity` renders cached content before refreshing. Backend ETag 304 and changed-file response passed integration tests. Android update, offline fallback, invalid-config recovery and navigation still need device tests.

Existing APKs can change text, image references, page order, page count up to 30, and links among those allowed actions. They cannot gain a new native renderer, Java Activity class, checkout flow, permission or arbitrary executable behavior from JSON. The future design should use a typed component registry, capability/schema negotiation, staged publication, version history, last two valid local manifests and reviewed publishing permissions. It should continue to forbid remote DEX/JAR, scripts, arbitrary intents and arbitrary URLs.

## Coverage assessment

The matrix records **104 requirements**: **5 implemented and verified (4.8%)**, **40 implemented but not verified (38.5%)**, **54 partially implemented (51.9%)**, **1 not implemented (1.0%)**, and **4 blocked (3.8%)**. This is a verification score, not a claim that the other requirements are absent. The prioritized gap list and phased sequence are in [DEVELOPMENT_ROADMAP.md](DEVELOPMENT_ROADMAP.md).
