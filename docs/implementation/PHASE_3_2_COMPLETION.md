# Phase 3.2 — shared native UI foundation

Baseline: clean `master` at `08dc220ce6b3cd4803d178a7ee3b84af14c7ea60`. The Phase 3.1-R independent design gate passed and the owner explicitly approved its visuals and Phase 3.2 work. This implementation stops at the shared foundation; screen-body refits belong to Phase 3.3.

## Changes and decisions

- `ThemeTokens` now has the approved semantic palette, dp/sp roles, actual luminance and contrast functions, safe accent ink and F1 essential-outline selection. The selected `#RRGGBB` remains the exact opaque primary fill. `ThemePreferences` keeps the existing preference name/key and six swatches; preview parses without a write, while Apply and Reset retain their established behavior.
- Added `ShopAppBar`, adaptive four-destination `ShopBottomNav`, `ShopControls` (buttons, fields, search/clear and chips), `ProductImageView`, and vector back/tab/search/clear assets. `StateView` adds a pending indicator and only changes its live message when text changes. Catalog, Auth, Settings, Explore directory and detail receive necessary shell wiring; their existing content/controller bodies remain.
- `AppServices` owns a small `NavigationState`; `AppNavigator` maps its bounded keys onto the existing Activities and five remote actions. Eight history entries are retained; oldest eviction falls back to Shop, and return to the immediate predecessor tab coalesces history. Repeated active tab taps do nothing. Top-level Activities reorder to the front and retain their live controllers. Child product and remote routes use exact keys; a remote page can change in place without a second controller refresh. Catalog actions clear the visible query and preserve the previous Shop filter/scroll anchor for return. Minimal snapshots support rotation/process restoration without credentials or loaded records.
- `AppActivity` applies root safe-area insets once, guards modern inset/contrast APIs, uses a dark navigation bar with light icons on API24/25, and hides bottom navigation while the IME occupies the screen. It retains the existing Activity-owned `TaskScope` cancellation. No repository, database, backend protocol, authentication or remote-cache semantics changed. Glide remains responsible for image request ownership and caching.

## Changed files

- Application container and tokens: `android-boilerplate/app/src/main/java/com/example/shop/AppServices.java`, `data/ThemeTokens.java`, `data/ThemePreferences.java`.
- Existing UI wiring: `ui/AppActivity.java`, `ui/AppNavigator.java`, `ui/AuthActivity.java`, `ui/CatalogActivity.java`, `ui/ProductAdapter.java`, `ui/ProductDetailActivity.java`, `ui/RemoteActivity.java`, `ui/SettingsActivity.java`, `ui/StateView.java` (under the same `app/src/main/java/com/example/shop/` root).
- New shared UI: `ui/NavigationState.java`, `ui/ShopAppBar.java`, `ui/ShopBottomNav.java`, `ui/ShopControls.java`, `ui/ProductImageView.java` (same source root).
- Native resources: `android-boilerplate/app/src/main/res/values/strings.xml`, `styles.xml`; `drawable/ic_back.xml`, `ic_clear.xml`, `ic_search.xml`, `ic_tab_shop.xml`, `ic_tab_explore.xml`, `ic_tab_account.xml`, `ic_tab_settings.xml` (under `app/src/main/res/`).
- Tests: `android-boilerplate/app/src/test/java/com/example/shop/data/ThemePreferencesTest.java`, `ui/NavigationStateTest.java`; `app/src/androidTest/java/com/example/shop/ui/UiFoundationDeviceTest.java`.
- Documentation: `docs/architecture/ARCHITECTURE.md`, `docs/audit/REQUIREMENTS_MATRIX.md`, this report.

## Verification performed

| Check | Result |
|---|---|
| Node 20.20.0 `npm ci` in `server/` | Passed, 114 packages added |
| Node 20.20.0 `npm test` | 32/32 passed |
| Node 20.20.0 `npm audit --audit-level=low` | 0 vulnerabilities |
| Isolated `javac --release 17` plus JUnit 4.13.2 for `ThemePreferencesTest` and `NavigationStateTest`, with minimal Android preference stubs | 11/11 passed |
| Isolated Java API-signature compilation of `ShopControls`, `ShopAppBar`, `ShopBottomNav` and `ProductImageView` against a cached Android API jar, Glide 4.16 and minimal host/fragment/resource stubs | Passed; this is not an app or instrumentation build |
| Independent Java probe of 10,000 seeded opaque RGBs plus navigation anchor/cap | Passed |
| `android-boilerplate/gradlew.bat testDebugUnitTest --no-daemon` | Could not start: installed JDK 26 gives Gradle 8.9 `Unsupported class file major version 70` |

`UiFoundationDeviceTest` prepares six instrumentation methods for real app-bar/tab dimensions and accessibility semantics, active-tab no-op, exact preference persistence/contrast, repeated inset application, child Back target and product parent survival. The measured navigation test asserts one or two rows from the running device's width/font scale; rerun it at 100/130/200% and narrow/wide/landscape configurations. These sources were **not** compiled or executed locally. No APK, test APK or AAB was built. The Android SDK is absent locally. Online `testDebugUnitTest`, `lintDebug`, `assembleDebug` and `assembleDebugAndroidTest` on a compatible JDK/SDK, followed by API24 and current-device instrumentation, remain required. Packaging alone will not prove device assertions.

## Native review and open limits

At 390dp/100% and 320dp/200%, compare the native app bar, four labeled tabs (two rows at narrow/large text), 48dp actions, exact accent fill and readable border to the approved Phase 3.1-R boards. Check 130% and 200% font scaling, landscape, TalkBack focus/announcement order, physical Back, gesture/three-button bars, keyboard resizing, catalog anchor, rapid tab taps and remote page return. These are **open device checks**, as are 10k-record/100-page traces, jank and heap measurements. The shell is wired, but catalog/detail/auth/settings/Explore content has not received its Phase 3.3 visual refit.

F1 is covered by local contrast checks, including `#F9D65C`, `#173F35`, `#FF0066`, black/white and seeded arbitrary RGB; rendered native contrast remains open. F2 is an integration condition: account UI may report only neutral local sign-out for `SIGNED_OUT`, empty ledger, expiry or reset. It may say server sign-out was confirmed only after an acknowledged revocation outcome for the relevant session(s). This phase does not alter `AuthController` or invent a confirmed state.

Stop at the independent online Phase 3.2 foundation audit. Do not start Phase 3.3 automatically.
