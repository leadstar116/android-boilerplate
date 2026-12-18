# Phase 2B.2 — SQLite migrations and verified category synchronization

**Base:** `2d0a9e5` on `master`. **Scope:** version existing SQLite stores and make category cache synchronization verify the existing API v1 hash contract. Java, minSdk 24, Glide, Repository–Model–View plus presentation controllers, Node.js 20, Express, better-sqlite3 and API v1 shapes are retained. No APK was built locally. Migration tests use temporary or uniquely named fixture databases; no real user database was opened by the tests.

## Architecture decisions

| Area | Decision | Data safety rule |
|---|---|---|
| Hash v1 | Record: lowercase SHA-256 of UTF-8 `JSON.stringify([id,title,sortOrder])`. Snapshot: lowercase SHA-256 of UTF-8 `JSON.stringify(orderedRecordHashes)`, sorted by `sortOrder,id`; empty is `[]`. Java writes exact canonical bytes itself. | Hashes verify consistency, not authenticity; HTTPS remains necessary in production. |
| Value bounds | ID is a positive JavaScript safe integer; sort order is signed 32-bit; title is 1–200 UTF-16 code units with paired surrogates. Case, whitespace and Unicode code points are preserved. | No coercion, normalization, overflow or lossy replacement. |
| Response validation | Require exact fields/types, all record hashes, unique IDs, order and snapshot hash before starting a write. `unchanged` requires the sent trusted hash and no categories. | Missing, partial, malformed and tampered responses cannot delete cache rows. A verified complete empty snapshot can. |
| Cache trust and repair | Rehash actual SQLite values and compare the versioned marker. If untrusted, fetch a full snapshot. If trust is lost during an unchanged request, attempt one full repair. | Failed validation or network access leaves existing rows and markers in place, but untrusted rows are not advertised as verified. |
| Android v1→v2 | Keep `categories` and `meta`; add `categories_order_idx(sort_order,id)`; remove only legacy category hash markers. Use the transaction owned by `SQLiteOpenHelper`. | Preserve rows and unrelated metadata. Unknown upgrades/downgrades fail without reset. |
| Android merge | Diff actual local title/order/hash; insert or update changed rows, delete IDs absent from a fully verified snapshot, and write both markers in one transaction. | No `REPLACE`; rollback preserves prior state; verified no-op writes zero rows or metadata. |
| Server v0→v1 | Fingerprint the exact unversioned schema; transactionally add `schema_migrations` with SHA-256 checksum and set `PRAGMA user_version=1`; verify schema, integrity and foreign keys. | Fresh and legacy DBs converge. Unknown/future/drifted schemas fail; existing categories, products, users, password hashes, sessions and metadata survive. |

The catalog controller still shows cached categories before its refresh, and repository work remains on the existing bounded I/O executor. `CategoryStore` synchronizes public operations, SQLite WAL supports concurrent readers, and merge transactions publish rows and markers together. The server enables WAL after a successful migration. Neither API routes nor response field names changed. Remote configuration and authentication protocols were not changed.

## Fixtures and verification

The root `category-hash-v1-vectors.json` is the user's authoritative original fixture, preserved unchanged: seven record vectors and three snapshot vectors. Both Java and Node tests assert its exact canonical strings and SHA-256 digests. `fixtures/category-hash-v1-vectors.json` adds UTF-8 byte hex, empty and tied-order snapshots, realistic Unicode/escaping, safe integer bounds and rejected duplicate, order, type, overflow, extra/missing field and corruption cases. `fixtures/generate-category-v1-vectors.js` records how extended expected values were independently generated using Node `JSON.stringify` and SHA-256. The server migration test uses an independent pre-versioned `server/test/fixtures/legacy-v0.sql` with nonempty catalog, auth/session and metadata rows.

| Check | Result | Scope |
|---|---|---|
| Node.js 20 `npm test` | **14/14 passed** | Nine existing API/auth/catalog/remote tests, two hash fixture tests, three fresh/legacy/rollback/unknown-schema migration tests. |
| Isolated Java `javac --release 17` and JUnit 4 | **12/12 passed** | Canonical bytes/hash, strict snapshots, synchronizer repair/failure, and row merge planning. Includes checked `JSONException` compatible signatures. |
| `git diff --check` | Passed | Whitespace check. |
| Android instrumentation | **Prepared, not run** | Fresh/v1 migration and schema equivalence; preservation; unknown version; trigger-count no-op and rollback; corrupt cache/offline repair on uniquely named fixture DBs. |
| Android build, lint, install and device workflows | **Not run locally** | Independent online gate, including API 24 and current Android. No APK compilation claim. |

The online gate should run the 37 pre-existing Android Gradle JVM tests alongside the new tests, compile the Android app and instrumentation package, execute `CategoryStoreMigrationTest` on API 24 and a current device, and exercise category refresh offline, tampered payload, title/order changes, filter behavior, rotation and catalog restoration. It should confirm no failures in auth, remote screens, Glide image loading or API v1 contracts. A production migration should first be rehearsed on a backup of representative data; this local work did not touch a production database.

## Changed files

- Android source: `android-boilerplate/app/src/main/java/com/example/shop/model/{Category.java,CategoryHashV1.java,CategorySnapshotValidator.java}`; `data/{CatalogRepository.java,CategoryMergePlan.java,CategoryStore.java,CategorySynchronizer.java}`.
- Android tests/config: `android-boilerplate/app/src/test/java/com/example/shop/model/CategoryHashV1Test.java`; `data/{CategoryMergePlanTest.java,CategorySynchronizerTest.java}`; `app/src/androidTest/java/com/example/shop/data/CategoryStoreMigrationTest.java`; `app/build.gradle` test-only runner dependencies.
- Server source/tests: `server/src/{app.js,categoryHash.js,db.js,migrations.js}`; `server/test/{category-hash.test.js,migrations.test.js,fixtures/legacy-v0.sql}`.
- Shared fixtures/docs: root `category-hash-v1-vectors.json`, `fixtures/{category-hash-v1-vectors.json,generate-category-v1-vectors.js}`, this report, `docs/architecture/ARCHITECTURE.md`, `docs/audit/REQUIREMENTS_MATRIX.md`.

## Remaining limits and phase boundary

Android SQLite behavior, resource compilation and runtime workflows require the independent online/device gate. The local Java suite exercises pure model/repository orchestration, not Android `SQLiteOpenHelper` or Keystore. The migration deliberately rejects unknown schema drift rather than guessing a repair path. The current Android cache is local data; if its contents are corrupt, they may still be displayed as stale data before refresh, but cannot be used as a trusted conditional hash.

Phase 2B.4 backlog remains: idempotent revocation for already invalid tokens, durable pending-revocation retry lifecycle, and typed network failure classification. Do not begin Phase 2B.3, remote configuration protocol changes or UI redesign until the Phase 2B.2 architecture verification gate is complete.
