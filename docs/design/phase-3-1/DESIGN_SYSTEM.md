# Everyday Shop — proposed design system

This is a **proposal**, not Android source. It keeps the current brand, Java Views, API 24 floor and saved color behavior. The offline [review page](mockups/index.html), [CSS](mockups/styles.css), and [render source](mockups/mockups.js) are editable design references.

## Direction

Warm ivory canvas, near-black ink, forest action color, concise editorial headings, quiet borders, and original product-photo concepts. Keep one-column product rows at phone widths: product title, category and price stay readable, and the current paginated RecyclerView maps directly to the row. Use a white surface to separate content from canvas; avoid decorative gradients and stacked shadow layers. Existing category illustrations remain the actual current image source until a separately approved asset change. No alternate brand is proposed.

## Semantic tokens

| Token | Proposal | Use |
| --- | --- | --- |
| Canvas | `#F7F6F2` | Screen background, status bar protection |
| Surface | `#FFFFFF` | Cards, fields, navigation, remote blocks |
| Ink / text | `#18241F` | Main text, selected filter, API 24 navigation bar |
| Secondary text | `#4E5B53` | Descriptions, helper copy |
| Required control outline | `#7D8980` | Field and interactive control boundaries |
| Decorative divider | `#D4DCD5` | Separators only; not sole control boundary |
| Primary/accent | `#245B51` | Default action, active navigation, text links if contrast passes |
| On accent | `#FFFFFF` | Text on default primary surface |
| Disabled surface/text | `#E6E9E3` / `#667169` | Disabled controls; labels still identify state; never rely on opacity alone |
| Focus | `#1D4ED8` | 2dp focus ring with 2dp offset, plus selected text/shape |
| Error | `#A02936` | Error text and 2dp field outline |
| Success | `#225F46` | Confirmed state only |
| Skeleton | `#E0E7DF` | Decorative loading blocks, shape matched to final content |
| Status bar | Canvas with dark icons | API 24+ where supported; inset-protected content |
| Navigation bar | `#18241F` with white icons | API 24-safe three-button navigation; re-evaluate gesture mode by API |

Use the named semantic roles throughout Android code later, including StateView, remote renderer and settings previews. Do not persist a derived foreground or replace the existing preference key. Each selected color must recompute a contrasting foreground and semantic surfaces.

## Measured contrast

Computed with [contrast-check.js](mockups/contrast-check.js) using WCAG relative luminance; run `node docs/design/phase-3-1/mockups/contrast-check.js`. Normal text target is **4.5:1**, large text **3:1**, and essential nontext boundaries/state cues **3:1**. These are design-color calculations, not device accessibility results. See [WCAG 2.2](https://www.w3.org/TR/WCAG22/) and its [nontext criterion](https://www.w3.org/WAI/WCAG22/Understanding/non-text-contrast).

| Pair | Ratio | Intended role |
| --- | ---: | --- |
| Ink / canvas | 14.81:1 | Main text |
| Ink / surface | 16.02:1 | Main text |
| Secondary / surface | 7.13:1 | Body/supporting text |
| Secondary / canvas | 6.59:1 | Body/supporting text |
| Outline / surface | 3.64:1 | Essential field boundary |
| Primary / surface | 7.81:1 | Link, text button |
| White / primary | 7.81:1 | Primary button text |
| Error / surface | 7.33:1 | Error text/boundary |
| Success / surface | 7.52:1 | Confirmed status |
| Focus / surface | 6.70:1 | Focus ring |

Existing six saved swatches on white: forest 7.81, ocean 6.70, violet 5.38, amber 5.02, rose 5.85, slate 13.16. Proposed custom-color behavior: retain the exact user choice in storage and mark its swatch with a check plus “Selected”; use white or ink on the colored surface when at least 4.5:1. A bright `#F9D65C` uses ink (11.29:1) and ink for text on white because yellow itself is only 1.42:1 there. Dark `#173F35` uses white (11.67:1). Saturated `#FF0066` has no 4.5:1 foreground against either white or ink; proposal is to preserve the entered value but derive `#E00059` for full button surfaces (white text 4.87:1), with ink for text on white. This mapping is **not existing app behavior** and needs owner approval and device testing. Essential selection never depends on color alone.

## Native component dimensions and behavior

| Component | Proposed measurement and rule |
| --- | --- |
| Base grid | 8dp rhythm; 4dp half-step. Horizontal gutters 20dp at 390dp, 16dp at 320dp, max content width 680dp on wide phone. |
| Typography | Screen hero 28sp/1.12, app bar 20sp, section heading 18sp, product title 16sp, body 15sp/1.5, price 20sp semibold, labels 13sp bold, helper 12sp. All Android `sp`, no fixed-height text containers; allow 200% font. |
| App bar | 56dp minimum plus safe-area inset; back/account/settings each 48 × 48dp target. Brand/title may wrap or ellipsize only in app bar. |
| Top navigation | Catalog, Explore, Account, Settings labels with icon and active text; 64dp base plus bottom inset. Do not show a purchase tab. Detail/remote pages use back with their parent path. |
| Search | 52dp minimum, visible label or clear hint, query clear target 48dp, IME search action; preserve 300ms debounce and current title/category semantics. |
| Category filter | 48dp minimum chip/target; selected check/text and active-filter summary. All and category names retain existing IDs and server order. Horizontal scrolling with accessibility actions. |
| Product row | One column, 128dp minimum at 100% font, 112 × 112dp crop (`CENTER_CROP`/Glide), 12–16dp radius, 1dp boundary, whole row 48dp+ target. Grow height for long titles/200% font. |
| Product hero | Width fill, 1.28:1 target crop; descriptive image content name. Placeholder and error same aspect ratio, never collapse content. |
| Buttons and inputs | 50dp minimum visual height, 48dp touch target, 12dp radius. Persistent labels above fields; password reveal button 48dp and explicit show/hide state. Disable submit only during in-flight request. |
| Status/feedback | Inline banner with status word, concise cause and one recovery action; preserve retained content when safe. Announce material changes once, avoid announcing skeletons repeatedly. |
| Skeleton and footer | Match row/image/text geometry; no shimmer requirement. Pagination footer at least 56dp, specific “Load more failed / Retry” or “End of results” copy. |
| Explore item | Recyclable 64dp minimum row, title + short description, clear action; stable IDs. Render visible rows only, including 100-page directory. |
| Remote block | Heading 24sp, text 15sp, image 1.5:1 crop, registered action button 50dp minimum. Preserve manifest order/types, registered action allowlist and cache. |

Use Glide sizing/caching already present, RecyclerView stable IDs and granular notifications. Avoid nested vertical scrolling for a paged list, per-bind bitmap decode, off-screen page construction and decorative animation. The mockup HTML is only a visual review tool; native measurements and behavior are the implementation contract.

## Insets and system bars

On API 24/25, light navigation icons are unavailable, so keep a dark navigation bar with white icons. `SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR` starts at API 26 per [Android View API](https://developer.android.com/reference/android/view/View). For current target SDK devices, Android 15 enforces edge-to-edge and content must handle system-bar and IME insets; app bar, bottom navigation, list padding, and focused fields must stay visible. See Android's [Views edge-to-edge guide](https://developer.android.com/develop/ui/views/layout/edge-to-edge). This is a future native implementation and device verification item.
