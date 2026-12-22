# Everyday Shop — Phase 3.1-R design system

This is a **native Android Views proposal**, not application source. It keeps the Everyday Shop name, Java/API 24 floor and current color-preference semantics. [Offline mockups](mockups/index.html) and [editable source](mockups/mockups.js) show exact intended component use. The one-column catalog fits three complete seeded product rows above navigation at 390 × 844dp inner viewport and 100% type; at 200% type, rows grow and scroll.

## Semantic tokens

| Role | Value | Use |
| --- | --- | --- |
| Canvas / surface | `#F7F6F2` / `#FFFFFF` | Screen and card/field surfaces |
| Ink / secondary text | `#18241F` / `#4E5B53` | Main/supporting content |
| Essential control outline | `#7D8980` | Search, inactive chips, fields, swatches, clickable rows and secondary actions |
| Decorative divider | `#D4DCD5` | Separator only; never sole control boundary |
| Default primary / on-primary | `#245B51` / `#FFFFFF` | Forest action surface and its text |
| Safe accent ink | `#245B51` fallback | Links and selected navigation on white/canvas when a bright saved accent fails contrast |
| Focus | `#1D4ED8` | 3dp ring with 2dp offset, in addition to label/check |
| Error / success | `#A02936` / `#225F46` | Error and confirmed state only |
| Disabled surface / text | `#E6E9E3` / `#4E5B53` | Disabled action with explicit progress/capacity explanation |
| Skeleton | `#E0E7DF` | Decorative placeholder in final content geometry |
| Status / navigation bars | Canvas with dark icons / `#18241F` with white icons | API 24 safe bar pairing; insets required |

Use semantic roles in future `ThemeTokens`, shared components, `StateView` and remote renderer. The saved six swatches are exactly forest `#245B51`, ocean `#1D4ED8`, violet `#9333EA`, amber `#B45309`, rose `#BD294D`, slate `#263238`. Custom `#RRGGBB` remains opaque and **the exact visible button surface** after Apply. Do not remap the selected visible color. Derive a black or white button foreground and a separate safe ink for text, focus and outlines on white/canvas. Preserve the current preference key, immediate swatch/reset and validated custom Apply behavior; an unapplied live preview does not persist.

## Measured contrast

Run [contrast-check.js](mockups/contrast-check.js) for WCAG relative-luminance calculations. [WCAG 2.2](https://www.w3.org/TR/WCAG22/) specifies 4.5:1 for normal text and 3:1 for large text and essential nontext cues. These are design color calculations, not Android device evidence.

| Pair | Ratio | Role |
| --- | ---: | --- |
| Ink / canvas; ink / white | 14.81:1; 16.02:1 | Main text |
| Secondary / canvas; secondary / white | 6.59:1; 7.13:1 | Body/helper text |
| Outline / canvas; outline / white | 3.37:1; 3.64:1 | Essential control boundaries |
| Forest / white; white / forest | 7.81:1 | Links and default button |
| Error / white; success / white; focus / white | 7.33:1; 7.52:1; 6.70:1 | Status and ring |

Existing swatches on white: forest 7.81, ocean 6.70, violet 5.38, amber 5.02, rose 5.85, slate 13.16. Saved custom bright `#F9D65C` uses **black** on its button (14.80:1); yellow itself is 1.42:1 on white, so links/navigation use safe forest ink. Dark `#173F35` uses white (11.67:1). Saturated `#FF0066` uses **black** (5.44:1); proposed ink would be 4.15:1. Selecting whichever of black/white has at least 4.5:1 preserves arbitrary RGB surfaces. The mockups show all six named swatches, saved bright/dark/saturated custom choices, unapplied preview, invalid hex, selected custom check/label and reset. Selection is not color alone.

The browser review checked **computed** outlines and theme button/link pairs in all those variants. The former low-contrast `#AEBDB0` control border is no longer used. Decorative skeleton and separator colors are not presented as essential boundaries.

## Native component contract

| Component | Proposed measurement and behavior |
| --- | --- |
| Spacing/type | 8dp rhythm with 4dp increments; 19dp catalog gutter at 390dp, 14–16dp at 320dp, content cap 680dp at wider widths. App bar 20sp, screen heading 23–26sp, section heading 18sp, product title 16sp, price 19sp, body 15sp, label 13sp, helper 12sp. Use `sp`, allow 130/200% wrap and scroll. |
| App bar/navigation | 56dp bar plus status inset. Top-level Shop/Explore/Account/Settings have **no Back arrow**; detail and remote child pages have 48 × 48dp Back. Four labeled tabs use 64dp plus bottom inset; at 200% type, two rows keep all labels readable. Use one consistent native-compatible vector/drawable icon set, not emoji or font symbols. |
| Search/filter | 50dp search. 48 × 48dp clear-query target preserves selected category. Category chips are 48dp minimum and follow actual server order: All, Electronics, Home & Living, Accessories, Outdoor. The selected chip has check and label. Active filter summary has separate 48dp clear-all. Horizontal chip scrolling exposes later categories without clipped labels. |
| Product row | Single column, 106dp minimum at 100% type, 88 × 88dp `CENTER_CROP`/Glide image, 16dp radius, `#7D8980` boundary and whole-row target. Stable IDs and granular updates remain. Skeleton row and media match loaded geometry; long titles grow height. |
| Detail hero | Width fill at 1.28:1; loaded image, skeleton and image-failure placeholder share exact bounds (390 × 304.69dp in browser proposal). Keep the category/title/price/description order and no purchase CTA. |
| Buttons/fields | 50dp minimum control height, 48dp hit area, 12dp radius, persistent input labels, 48 × 48dp password reveal. During in-flight auth, disable duplicate submit/mode toggle; capacity failure blocks another login until pending revocations clear. |
| Feedback | Progress, pending, offline, error and success have different text and simple vector shapes. One contextual recovery action; retained product/page content stays visible when safe. Announce material state changes once in native code. |
| Pagination/Explore/remote | Footer at least 56dp, specific append retry/end wording. Explore uses recyclable ~62dp rows; 100-page specimen displays only eight visible row examples. Remote retains four allowed blocks and five registered actions, manifest order and last-known-good cache. |

Keep a shallow native view tree, RecyclerView recycling and Glide sizing/caching. Avoid per-bind image decode, off-screen remote page construction, unnecessary list copies and animated placeholders. HTML is a review artifact only; Android TalkBack, touch, IME, bar insets and performance require later device tests.

## System bars and insets

API 24/25 cannot request light navigation icons, so use the dark navigation bar and white icons there; the flag starts at API 26 per the [Android View reference](https://developer.android.com/reference/android/view/View). On Android 15 with target SDK 35, edge-to-edge requires explicit bar/IME inset handling for app bar, bottom navigation, list padding and focused fields. See the official [Views edge-to-edge guide](https://developer.android.com/develop/ui/views/layout/edge-to-edge). The mockup keyboard only illustrates reserved space and scrolling.
