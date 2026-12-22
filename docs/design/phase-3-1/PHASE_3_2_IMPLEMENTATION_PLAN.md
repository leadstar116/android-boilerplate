# Proposed Phase 3.2: shared native UI foundation only

**Approval gate:** Do not start native work until the owner approves the [revised visuals](mockups/index.html), [design system](DESIGN_SYSTEM.md) and [state/navigation specification](SCREEN_SPECIFICATIONS.md). This plan makes the next step reviewable; it is not implementation authorization. Phase 3.2 would establish shared UI primitives and regression tests. **Screen-by-screen integration is proposed for a later Phase 3.3 gate**, after the shared foundation passes independent review.

## Phase 3.2 foundation sequence

1. **Semantic tokens and preference adaptation.** Expected existing files: `android-boilerplate/app/src/main/java/com/example/shop/data/ThemeTokens.java`, `ThemePreferences.java`, `app/src/main/res/values/styles.xml`, `strings.xml`. Keep the saved preference key, exact opaque hex, six swatches and immediate/Apply/reset semantics. Add black/white foreground selection plus independent safe accent ink, control outline, focus and status tokens. Test every swatch, bright/dark/saturated custom values, invalid hex, persistence and contrast. No database or API change.
2. **Composable native controls.** Expected new small `ui` classes (names proposed): `ShopAppBar.java`, `ShopBottomNav.java`, `ShopControls.java`, `StatusPanel.java`, `ProductImageView.java`. Update `ui/StateView.java` only to consume shared status roles. Use Java Views, 48dp targets, persistent labels, field errors, vector/drawable icons and API24-safe system bars. Add drawable/vector resources under `app/src/main/res/drawable/` and strings under `values/`. Avoid a deep Activity base hierarchy or DI framework. Unit/instrumentation checks should verify hit areas, status icon semantics and no duplicate accessibility announcements.
3. **Insets and deterministic navigation shell.** Expected existing files: `ui/AppActivity.java`, `AppNavigator.java`, `TaskScope.java`, `app/src/main/AndroidManifest.xml` only if IME/inset policy requires it; small navigation state holder if needed. Implement one logical top-level destination instance, bounded tab history, child detail/remote parent return, repeated-tap no-op, saved tab/filter/scroll/form state, system Back and rotation. Preserve controller request cancellation and resource-key stale-response protection. Test tabs, child Back, remote registered actions, category deep links, rotation/process recreation and no extra network requests.
4. **Foundation gate.** Compile Java unit and instrumentation sources, run relevant tests and lint, then use the owner's independent online APK gate; do **not** build an APK locally under the current workflow. Execute API24/current-device checks for system bars, IME, 100/130/200% type, TalkBack order, focus, 48dp targets and accent contrast. Record gaps before any screen rollout.

The existing `presentation` controllers, repositories, SQLite category store, Glide use, auth ledger/session lifecycle, Express/SQLite backend, API v1 fields and remote-screen schema remain untouched by the design phase. Phase 3.2 should modify those layers only if a concrete regression test proves a foundation issue and the owner approves its scope.

## Proposed later Phase 3.3 screen integration

After the foundation gate, integrate one destination at a time with visual and behavioral comparisons against approved frames:

| Order | Expected existing files | Regression focus |
| --- | --- | --- |
| Catalog/detail | `ui/CatalogActivity.java`, `ProductAdapter.java`, `ProductDetailActivity.java`; `presentation/CatalogController.java`, `PaginationState.java`, `ScreenLoader.java`, `ScrollRestoration.java` only if required by tests | Search/category/cursor, cached category versus offline product truth, independent category retry, append retry, 10k+ paging, image geometry, return scroll, Glide memory |
| Auth/account | `ui/AuthActivity.java`; `presentation/AuthController.java`, `AuthState.java` only if required by presentation tests | Every Kind/user/pending combination, 400/401/409/429/generic, duplicate submit, server sign-out pending/failed/confirmed, capacity, reset warning, no false signed-in text |
| Settings | `ui/SettingsActivity.java`, `data/ThemeTokens.java`, `ThemePreferences.java` | Exact custom hex surface and safe foreground/links; selected/check/focus, immediate swatch/reset, validated Apply, API24 bars |
| Explore/remote | `ui/RemoteActivity.java`, `RemotePageAdapter.java`, `RemoteBlockRenderer.java`; `presentation/RemoteController.java` only if required | Retained cache on refresh, no-cache unsupported/invalid, 100-page recycling, four block/five action allowlist, back position, update without reinstall |

Run the same independent online compile/lint/unit/instrumentation packaging gate after each integrated slice, followed by device and trace evidence. No Node/Express/SQLite migration, auth redesign, new commerce feature, Kotlin, Compose, or remote protocol change is proposed.
