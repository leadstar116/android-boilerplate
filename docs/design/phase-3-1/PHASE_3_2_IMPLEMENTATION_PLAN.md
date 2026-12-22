# Proposed Phase 3.2 implementation plan — approval required

No app or server source is changed in Phase 3.1. This plan becomes actionable only after the owner approves the [mockups](mockups/index.html), [design tokens](DESIGN_SYSTEM.md), and [screen specification](SCREEN_SPECIFICATIONS.md). Preserve Java Views, API 24+, existing repository/presentation layer, SQLite, Glide, API v1 and declarative remote-screen semantics. The product concept photos are **not** approved production assets by approving layout alone; agree on image licensing/asset delivery separately.

## 1. Shared native foundation

Expected existing files: `android-boilerplate/app/src/main/java/com/example/shop/data/ThemeTokens.java`, `ThemePreferences.java`; `ui/AppActivity.java`, `AppNavigator.java`, `StateView.java`, `TaskScope.java`; `app/src/main/res/values/strings.xml`, `styles.xml`; `app/src/main/AndroidManifest.xml` for inset/IME policy only if needed. New small `ui` components may include `ShopAppBar`, `ShopBottomNav`, `StatusPanel`, `ProductImageView` and `ShopControls`, composed into Activities rather than a deep base class. Add semantic tokens and contrast derivation, 48dp targets, accessible labels, focus/announcement helpers, insets and a single top-level stack policy. Keep current preference storage and existing immediate swatch/custom Apply/reset behavior. Test token contrast for all six swatches and representative custom colors, preference persistence, navigation/back, and API24 fallback.

## 2. Catalog and detail

Expected files: `ui/CatalogActivity.java`, `ProductAdapter.java`, `ProductDetailActivity.java`, `StateView.java`; existing `presentation/CatalogController.java`, `PaginationState.java`, `ScreenLoader.java`, `ScrollRestoration.java` only if behavioral adjustments are justified. Use one-column rows with stable IDs and granular notifications; preserve search debounce, category ID, cursor, request cancellation, cached category context and scroll restoration. Keep Glide; size/crop image requests and preserve placeholder dimensions. Add accurate offline/empty/initial retry/append retry/end and image-failure copy. Unit tests: query/filter resource-key changes, no duplicate/stale paging, append failure/retry, rotation/return scroll. Instrumented tests: 320dp/200% font, RecyclerView item semantics, image failure, keyboard/insets and return-to-position.

## 3. Authentication and account

Expected files: `ui/AuthActivity.java`, shared controls, `presentation/AuthController.java`, `AuthState.java` only for presentation mapping if required; `res/values/strings.xml`. Preserve endpoint, session persistence and failure distinctions. Add persistent field labels, password reveal, field-linked validation, submit progress, clear verification/offline/revocation language, and explicit reset confirmation. Unit tests must cover every auth state mapping, safe errors, pending versus failed server revocation, duplicate submit, stale responses and local storage failure. Instrumented tests should cover TalkBack order, 200% font, keyboard, rotation and visible pending status.

## 4. Settings and theme

Expected files: `ui/SettingsActivity.java`, `data/ThemeTokens.java`, `ThemePreferences.java`, shared control source and `strings.xml`. Compact six swatches with check/selected label, custom live preview, validated Apply, Reset. Preserve stored color exactness; only derive safe action/foreground tokens after approval of the proposed saturated-color fallback. Test invalid hex leaves preference untouched; selected state survives process recreation; bright/dark/saturated text and control contrast. Include API24 system bar tests.

## 5. Explore and remote logical pages

Expected files: `ui/RemoteActivity.java`, `RemotePageAdapter.java`, `RemoteBlockRenderer.java`, shared controls and `strings.xml`; `presentation/RemoteController.java` only if the existing state mapping needs a small fix. Keep manifest schema, allowed blocks/actions, last-known-good cache, update without reinstall, unsupported/invalid fallback, and directory RecyclerView. Never construct an Activity from remote data. Tests: all four block render types, five allowed actions, 100-item directory recycling, cache refresh/failure, unsupported/missing page, back to directory position and no remote protocol changes.

## 6. Verification gate and rollout order

Implement one shared component and one screen at a time, with source review against the approved frames. Run Java unit/instrumentation compilation, lint, backend tests if any shared contract touched, and the independent online APK gate per the owner's workflow. Do not build an APK locally under the current instruction. After online packaging, execute real-device API24 and current-API visual/TalkBack/IME/inset tests at 100/130/200% font, 320/390/wide/landscape. Record performance traces for startup, 10k+ product paging, catalog jank, image memory, 100-page directory and navigation/update without reinstall. See the [acceptance checklist](SCREEN_SPECIFICATIONS.md#later-acceptance-and-performance-reproduction). Stop and fix regressions before expanding the rollout.

No Node/Express/SQLite schema or API changes, new commerce feature, remote manifest capability, Kotlin or Compose work is in this plan.
