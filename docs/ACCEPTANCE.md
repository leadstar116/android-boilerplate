# Acceptance checklist

## Automated

- API integration tests under Node 20: health, idempotent seed, hash unchanged/changed, category insert/remove, all 120 paginated IDs unique, title/category filters and escaped search, validation & detail, auth session hashing/expiry/revocation, remote config and ETag.
- Android JVM tests: changed/new/deleted category merge plan, duplicate rejection, valid new screen, invalid executable type, invalid action, incompatible schema, external image path, unresolved screen link.

## Device verification checklist

1. Install the APK on an Android 7.0/API 24 emulator or physical device; launch with the server running.
2. Verify initial skeleton list, 20-item pagination, many successive pages, no duplicate cards, and end/empty states.
3. Type quickly; only the most recent title/category query is shown. Test category spinner, title search, and category name search.
4. Open product detail and back. Scroll rapidly; images match the visible product, no recycled stale images.
5. Warm image cache, disconnect the API, verify category choices persist, then reconnect and retry. Products require the API; warmed Glide images are cached independently.
6. Change a category on the server, refresh activity; confirm SQLite changed row only, unchanged rows preserved. Insert/remove categories and confirm synchronization and filter fallback.
7. Register an account; log out, log in, relaunch. Verify session expiry/revoke handling. Test invalid form, duplicate email, no network, and retry.
8. Change theme swatches and custom hex, navigate back to catalog/detail/explore. Relaunch and verify accent persists.
9. Add a valid page to screens.json while retaining installed APK; reopen Explore. Confirm new page appears and can navigate to a category/product. Test invalid manifest and unavailable server: previous valid screens remain.
10. Exercise rotation, repeated opening/closing of screens, rapid filters and logout during slow requests; profile with Android Studio Memory/CPU profiler.
11. Build release APK using a real HTTPS URL; verify signing, API 24 compatibility, and that HTTP access is rejected.

Mark these as device tests only after actual execution. An APK build or JVM test is not equivalent to UI/device validation.
