# Phase 3.1 completion — design approval package

Baseline: `master` at `3fe2471a88320f4b286f7b5555943d982e0bf1c0`. Scope: documentation and offline mockups **only** under `docs/design/phase-3-1/`. No Android, backend, schema, configuration, remote protocol, or asset production path was changed. The attached Phase 2C-R audit was read as evidence; instructions inside it do not authorize further implementation. Its online host gate passed APK assembly, 143 Gradle unit tests, lint with zero errors/eight warnings, and instrumentation packaging. Device runs remain open.

## Package and visual inventory

| Path | Contents |
| --- | --- |
| [CURRENT_UI_REVIEW.md](CURRENT_UI_REVIEW.md) | Source-based inventory, actual data/asset mapping, behavior and gaps |
| [DESIGN_SYSTEM.md](DESIGN_SYSTEM.md) | Proposed semantic tokens, measured contrast, component sizes, theme/inset strategy |
| [SCREEN_SPECIFICATIONS.md](SCREEN_SPECIFICATIONS.md) | State matrix, navigation, restoration, responsive and accessibility contract, later performance/device checks |
| [mockups/README.md](mockups/README.md) and [mockups/index.html](mockups/index.html) | Offline named index and interactive state selectors; eight primary 390 × 844dp frames, eight visible recovery frames, three responsive frames (320dp, 200% text, 640 × 390dp landscape) |
| [mockups/mockups.js](mockups/mockups.js), [styles.css](mockups/styles.css), [contrast-check.js](mockups/contrast-check.js), [review-check.js](mockups/review-check.js) | Editable design source, reproducible contrast calculations and source smoke check |
| [mockups/assets/](mockups/assets/) | Four copied current server category illustrations and four original generated concept product photos |
| [PHASE_3_2_IMPLEMENTATION_PLAN.md](PHASE_3_2_IMPLEMENTATION_PLAN.md) | Proposed native component and screen rollout, exact source modules and verification gate; no implementation |

The review index exposes catalog result/loading/filter/no-match/offline/initial and append errors/end; detail content/loading/unavailable/image error/long content; login/register errors and progress; account verification, offline, expired, pending/failed/complete revocation and reset; settings saved/custom/invalid/bright/dark choices; Explore directory/cache/empty/error/100-page specimen; remote Discover/About/cache/unsupported/invalid/missing page and registered action specimen. The mockup controls change only the local design presentation.

## Design decisions and constraints preserved

- Retain **Everyday Shop** and propose a warm ivory/ink/forest native style. Single-column catalog rows at phone width keep title/category/price legible and map to the existing paged RecyclerView, stable IDs and granular updates.
- Keep API v1 fields, auth/session truth, SQLite category cache, Glide images, existing request cancellation, state and last-known-good remote cache. Current server image paths refer to category illustrations. Concept product photos are visibly labeled as design assets and cannot be mistaken for current API images.
- Keep supported remote heading/text/image/button blocks and screen/catalog/product/settings/account actions. No cart, checkout, payment, ratings, stock, wishlist, promotion, arbitrary remote code or new manifest capability is shown as a working feature.
- Preserve saved theme choice and immediate swatch/reset versus validated custom Apply semantics. A derived safe saturated-color surface is a proposed implementation choice requiring approval; the stored hex value would remain exact.
- Proposed top-level navigation and systematic insets/focus/announcement behavior require Phase 3.2 implementation and regression tests. Nothing in this package changes existing Activity behavior.

## Checks actually run

- Inspected source classes, strings, manifest, server seed/manifest and the independent audit. Verified exact sample product copy/prices, current category assets and existing color swatches against repository code.
- Opened the offline review page in local headless Chrome and inspected a 1440 × 3500 screenshot of all eight primary frames. No obvious clipping, overlap or unreadable primary text appeared; scrolling content intentionally extends below individual phone viewports. A separate 1440 × 1300 capture was also visually inspected. This is browser rendering, **not Android rendering**.
- `node --check` passed for `mockups.js`, `contrast-check.js` and `review-check.js`; `node mockups/review-check.js` rendered all 53 selectable states and found 19 visible boards with all local assets present. `node mockups/contrast-check.js` produced the ratios documented in the design system. This verifies design source and static colors, not dynamic device rendering.
- No APK build, backend test run, Android unit run, instrumentation run, TalkBack run or device performance measurement was performed for this design-only phase.

## Image provenance

The four `concept-*.jpg` images were created with the built-in image generation tool for this design review, then resized to 800 × 800 JPEG as local assets. Prompt themes: (1) a cream cotton throw with green stripe on a wooden chair in natural light; (2) dark wireless over-ear headphones on a neutral editorial backdrop; (3) handmade ceramic mug in warm light; (4) canvas tote in a calm leafy setting. Each prompt requested a single original product photograph without text, logo, watermark, people, or other products. No external image URL is required. The current-category PNGs are byte-for-byte copies of server assets. Production use of concept photography and image-path replacement remain separate decisions.

## Open approval and verification items

Owner approval should cover the overall visual direction; one-column catalog and labeled top-level navigation; typography/component sizes; account and offline language; six swatches and proposed custom-color fallback; remote-page renderer styling; and whether concept photography should be pursued as production assets. The owner can review [the offline frames](mockups/index.html) and [screen/state specification](SCREEN_SPECIFICATIONS.md) without a build.

After approval, Phase 3.2 still needs native implementation, independent online APK/JVM/lint/instrumentation compilation, API 24 and current-API device execution, TalkBack, keyboard/insets, 100/130/200% fonts, image failure, scroll restoration, 10k-product and 100-page performance traces. The Phase 2C-R device gate also remains separately open. **Stop at this design gate.**
