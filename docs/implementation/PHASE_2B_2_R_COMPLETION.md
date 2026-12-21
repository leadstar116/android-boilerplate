# Phase 2B.2-R — targeted SQLite integrity remediation

**Base:** `8b6c864358eb792af5a6194c7b446647f10bb43b` on `master`. The user-supplied independent Phase 2B.2 audit ZIP, `Android_Phase2B2_Audit_8b6c864.zip`, was reviewed before correction. It compiled the prior APK and instrumentation package and passed 46/46 Gradle JVM tests, but executed no Android device tests. It reproduced the backend schema-filter defect on better-sqlite3 and identified Android raw-value narrowing through SQLite and Java projection; it did not demonstrate that projection on an Android Cursor. This remediation changes only those two integrity boundaries.

## Corrections and decisions

| Finding | Correction | Safety property |
|---|---|---|
| R1: `getInt` could narrow `sort_order` and trust a hash for different raw data | `CategoryStore` uses `Cursor.getType` for ID/title/order/hash and metadata; integer fields are read with `getLong`, validated before conversion, and passed through pure `CategoryRowInspector`. It rejects unsafe IDs, out-of-range or noninteger orders, non-TEXT titles/hashes, malformed titles/surrogates and incorrect record hashes. | No corrupt raw row contributes to a trusted snapshot or conditional request. Read/conversion or schema errors fail safely instead of becoming a verified empty snapshot. |
| R1: corrupt row might be skipped by a projected diff | The SQLite adapter retains every readable row ID separately from verified/displayable rows. `CategoryMergePlan` compares verified content with the complete stored-ID set. A corrupt ID in a verified full response is updated; an absent ID is deleted only after complete response validation. | No `REPLACE` or database reset; metadata and row changes remain one transaction. Fully trusted no-op still writes zero rows/markers. Invalid or missing response leaves raw rows and markers intact. |
| R2: SQL `LIKE 'sqlite_%'` treats `_` as a wildcard | Both schema signature and empty-database detection now use `name NOT GLOB 'sqlite_*'`, which excludes the literal internal prefix only. | `sqliteXcustom` is recognized as unknown. Fresh, legacy and valid v1 databases and legitimate `sqlite_autoindex` objects keep their existing behavior. `LEGACY_SQL`, `V1_SQL`, checksum and ledger format are unchanged. |

The cache-first controller flow and existing v1→v2 Android migration are unchanged. Invalid local category rows are omitted from the cache list until repair, while their IDs remain available to the merge. The original API v1 routes, fields, record/snapshot hash semantics, Java/API 24 floor, Glide, Node 20, Express and SQLite remain unchanged. The authoritative root fixture is byte-for-byte unchanged: SHA-256 `de84819583cda5e935f4891f518c87a10fc9fbb441400e05eda5f42abcd094b0`, matching the audit.

## Regression evidence

| Check | Result |
|---|---|
| New backend drift regression before fix | Failed on a fresh file containing `sqliteXcustom`, reproducing R2. |
| Node 20 `npm ci` | Passed; 114 packages installed, 0 vulnerabilities reported by install. |
| Node 20 `npm test` | **15/15 passed**, including all 14 prior tests and the new fresh/legacy/versioned unknown-object test. The test compares schema, user_version, records and ledger before and after rejection. |
| Node 20 `npm audit --json` | **0 vulnerabilities** across all audited dependencies. |
| Isolated Java `javac --release 17` + JUnit | **16/16 passed**, including all 12 prior category tests and four new row-inspector/merge-planning tests. The narrowing example `4294967296L → 0` is asserted, while the inspector rejects the raw long. |
| `git diff --check` | Passed. |
| Android compilation, lint, APK build, instrumentation execution | **Not run locally for this remediation.** No local APK was built. |

`CategoryStoreMigrationTest` now prepares isolated Android SQLite fixtures for `4294967296`, `-4294967296`, REAL `0.5`, nonnumeric TEXT, BLOB title/hash, empty title, malformed hash/marker, BLOB marker/version and unsafe ID. Each case checks actual SQLite `typeof`, refuses a conditional hash, preserves raw rows and metadata after a missing response, then repairs from a fully validated snapshot. Existing instrumentation covers v1→v2 preservation, unknown version, tampered response, no-op zero-write trigger counts and rollback. New tests cover signed 32-bit order bounds, maximum safe ID, changed/deleted/inserted rows, a verified empty snapshot and a missing-table read failure that must not become an empty trusted cache. All instrumentation remains **prepared, not executed**; the independent online gate must compile it, and separate API 24/current-device execution must run it.

## Changed files

- Android source: `android-boilerplate/app/src/main/java/com/example/shop/data/{CategoryStore.java,CategoryMergePlan.java,CategoryRowInspector.java}`.
- Android tests: `android-boilerplate/app/src/test/java/com/example/shop/data/{CategoryMergePlanTest.java,CategoryRowInspectorTest.java}` and `app/src/androidTest/java/com/example/shop/data/CategoryStoreMigrationTest.java`.
- Backend: `server/src/migrations.js` and `server/test/migrations.test.js`.
- Documentation: this record, `docs/architecture/ARCHITECTURE.md`, `docs/audit/REQUIREMENTS_MATRIX.md`.

## Remaining gate and risk

The Android Cursor's type reporting, SQLite update/rollback behavior and the new instrumentation source still require online compilation and device execution on API 24 and a current version. The audit's earlier APK/JVM/lint pass applies to the base commit, not to this remediation. A database with an unreadable primary key or schema/I/O failure is deliberately left untouched and reported as an error; recovery requires diagnosis rather than reset. Valid local rows remain available during an offline refresh, but malformed rows are not displayed as verified cache content. Full catalog, auth, settings, remote-screen, image and lifecycle workflows remain device regression checks.

Stop after the independent Phase 2B.2-R gate. Phase 2B.3, authentication redesign, remote-screen protocol changes and UI redesign remain outside this work.
