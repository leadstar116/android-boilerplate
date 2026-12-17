# UI/UX audit and design proposal

**Evidence level:** source inspection of `A/ui/*.java` and `server/config/screens.json` (`A/` is `android-boilerplate/app/src/main/java/com/example/shop/`). No emulator/device was available, so every visual judgment below is provisional. **Screenshots captured: 0/9 screen groups.** A rendered review at API 24, a small phone, a large phone and landscape remains required.

## Current screen review

| Screen/state | Source observation | Main issue and priority |
|---|---|---|
| Product listing | 26sp store title, two top action buttons, search, Spinner, 124dp horizontal cards, 96dp image, category/title/price | Dense header pushes merchandise down; generic repeated category art weakens product identity. Fixed widths risk clipping on narrow screens. **P1** |
| Product detail | Back title, 260dp image, title, price and description | No clear purchase or availability context; image is generic illustration. Detail load has a basic gray rectangle, not a coherent skeleton. **P1** |
| Login/registration | One-column native fields, inline error text, mode toggle | Limited trust cues, password visibility/help and focus/keyboard treatment; duplicate/429 feedback depends on raw API message. **P1** |
| Settings | Six full-width colored buttons, hex field and reset | Swatches dominate the screen, selection marker is text, arbitrary accent combinations need full contrast review. **P1** |
| Category filtering | Native Spinner populated from cache | Low discoverability, little visible active-filter context, no chip count or clear affordance. **P1** |
| Search | Single search box with 300 ms debounce | No search affordance beyond hint, no clear button, loading/result count, or recent query cues. **P2** |
| Skeleton | Seven static card rows with fixed bars | Static gray shapes have no responsive sizing or transition polish. **P1** |
| Server-driven Explore/pages | Discover shows one button per page; pages stack text/image/buttons | Looks like a utility menu; no reusable card/section variants or navigation hierarchy. **P1** |
| Empty/error/offline | Text and Retry; category failure is tappable status text | Generic messages, offline indistinct from server failure, retry touch target for category state unknown. **P1** |

## Cross-screen findings

The shared `AppActivity` uses a neutral background, white surfaces, 16dp root inset, 48dp minimum button height and a luminance-based button foreground. This creates a consistent starting point, but the typography scale, layout rhythm, image treatment, selected states and navigation hierarchy are sparse. Accessibility still needs TalkBack, font-scale, contrast, touch-target and focus-order verification. Programmatic view creation limits previewing and makes landscape/small-screen behavior harder to inspect. API 24 navigation bar icons cannot use the light-navigation flag, so the current white navigation bar may reduce system-control contrast on that OS version; test on device. Product cards have a whole-row click target, but no explicit button role or accessibility hint. Fixed skeleton widths and top navigation can crowd a 320dp screen. No orientation-specific layout or density screenshots exist.

## Proposed application-wide design system — “Atelier Market”

An original quiet-commerce direction: warm ivory surfaces, deep ink typography, restrained forest accent, generous product photography, subtle borders, and price as the strongest card annotation. Use Android 7 compatible native Views, Java, RecyclerView and Glide. Define tokens before individual screen work:

| Token group | Proposal |
|---|---|
| Color | Canvas `#F7F5F0`, surface `#FFFFFF`, ink `#17211E`, secondary `#58645E`, line `#DDE3DD`, forest `#245B51`, sale/accent only where meaningful. Theme choices replace accent while semantic surfaces remain stable. |
| Type | Display 28sp semibold; title 22sp; section 18sp; body 16sp; support 14sp; labels 12sp. Respect user font scaling and allow text wrapping. |
| Spacing | 4dp base scale; screen inset 16dp; section gaps 24dp; card inner gap 12dp; minimum interactive height 48dp. |
| Shape/elevation | 12dp cards, 16dp image corners, hairline borders, limited elevation; pressed/selected/focus states. |
| Components | App bar, search field, filter chips, product tile, price label, section heading, status panel, primary/secondary action, skeleton tile, remote content card. All use shared token and accessibility helpers. |
| Imagery | Aspect-ratio-reserved product imagery with branded neutral placeholder, error illustration, consistent crop, descriptive alt text, and versioned URLs. |

### Wireframe proposals (before implementation)

```text
CATALOG                    DETAIL                  ACCOUNT
┌ Shop         Account ┐    ┌ Back    Product ┐      ┌ Back   Account ┐
│ Find something good  │    │   large image   │      │ Welcome back  │
│ [ Search products  ×]│    │  image counter  │      │ Email         │
│ [All] [Home] [More]  │    │ Category        │      │ Password  👁  │
│ New for everyday     │    │ Product name    │      │ [ Sign in    ] │
│ [image]  Product     │    │ $ price         │      │ Create account │
│          $ price     │    │ About this item │      │ Help/error    │
│ [image]  Product     │    │ [ action area ] │      └───────────────┘
└───────────────────────┘    └──────────────────┘

EXPLORE                    SETTINGS                EMPTY/ERROR
┌ Explore ────────────┐    ┌ Appearance ──────┐    ┌ Search results ─┐
│ Editorial hero      │    │ Theme preview    │    │   simple icon   │
│ Curated collections │    │ ○ ○ ○ ○ ○ ○       │    │ Clear headline  │
│ [Collection card]   │    │ Custom color     │    │ Useful next step│
│ [Story/section]     │    │ [ Apply ]        │    │ [ Retry/Clear ] │
└──────────────────────┘    └───────────────────┘    └──────────────────┘
```

For login and registration, use one consistent form shell with distinct headings and field validation. Search and category filtering share the catalog’s search/filter bar and active-filter chips. Skeleton cards match final card dimensions. Remote pages use the same typography, image, section and action tokens as native screens. Error/empty/offline panels get distinct copy and one clear recovery action.

## Design acceptance before coding

Produce high-fidelity mockups for all nine screen groups and loading/error variants, plus token/component specifications. Review 320dp width, 200% font scaling, portrait/landscape, API 24 system bars, TalkBack order and measured WCAG contrast (4.5:1 normal text, 3:1 large text). Then implement shared components first. Capture screenshots of every implemented screen on an emulator/device and compare with approved mockups. A design proposal is included here; no redesign has been implemented in Phase 1.
