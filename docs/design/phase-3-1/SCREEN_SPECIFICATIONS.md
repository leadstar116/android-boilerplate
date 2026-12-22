# Screen and interaction specification

All frames are proposals in the offline [mockup index](mockups/index.html). Selectors expose the states below. Existing repository, controller, request cancellation, cache, API and manifest contracts remain the behavior baseline. Visual copy can be refined during implementation, but error semantics must remain accurate.

## Screen/state matrix

| Screen | Required states shown or selectable | Data/action mapping and recovery |
| --- | --- | --- |
| Catalog | Results, first-load skeleton, active query + category, no matches, cached category context/offline, initial error, append loading/error/end, long title | `CatalogActivity`/`CatalogController`, product/category repositories, `ProductAdapter`. Search title/category and existing cursor paging; clear query; choose one category; open product; initial retry or append retry independently. Cached categories may remain visible offline; product rows are not claimed cached. |
| Product detail | Content, loading, unavailable/not found, image failure, long description | `ProductDetailActivity`, product repository, Glide. Back returns to list context; retry unavailable/network cases when meaningful. No cart, stock, rating, purchase or availability fields. Image failure keeps reserved hero area with readable placeholder. |
| Login | Ready, invalid credentials, submitting, network unavailable, rate limited | `AuthActivity`/`AuthController`, auth repository. Email/password labels; password visibility; keyboard email/next/done; submit once; safe errors without raw response bodies. Toggle to register retains supported mode. |
| Registration | Ready, duplicate email, submitting, network failure | Same existing auth endpoint and validation. Confirmed registration leads to verified account only after valid response/session check. Duplicate email is a field-associated message; no new profile fields. |
| Account | Verified, signed out, checking/unverified, offline, expired, revocation pending/failed/complete, local-storage error, reset warning | Existing `AuthState` and controller. “Signed in” only after valid verification. Offline verification shows uncertainty and retry. Sign-out pending reports local sign-out plus server retry pending; remote failure never claims server completion. Destructive storage reset requires an explicit warning and confirmation. |
| Settings | Default selected, custom preview, invalid hex, bright and dark accent samples | `ThemePreferences`/`ThemeTokens`. Existing swatches commit immediately; custom hex previews visually while editing and commits only on Apply; Reset applies default. Selected label/check accompanies color. Invalid `#RRGGBB` leaves saved choice intact. |
| Explore directory | Current pages, loading, cached/offline, empty, initial error, synthetic 100-page stress specimen | `RemoteActivity`/`RemoteController`/`RemotePageAdapter`. RecyclerView keeps only visible rows; open logical page. “100 pages” is a scaling illustration, not a claim about the present manifest. |
| Remote logical page | Discover, About, loading, cached/offline, unsupported update, invalid update, removed/missing page, allowed action specimen | `RemoteActivity`/`RemoteBlockRenderer` and cached remote repository. Render only heading/text/image/button blocks in manifest order. Registered actions are logical screen, catalog, product, settings and account. Keep last-known-good page on bad refresh, show non-disruptive status/retry; unsupported/removed content gives a directory return. No arbitrary code or schema changes. |

## Navigation flows and restoration

1. **Browse → search/filter → detail → Back:** retain exact query, category, cursor data and scroll anchor. Returning from detail must not reload the first page or jump to top unless resource key changed. Clear search resets only the query; category remains selected until changed.
2. **Catalog/Explore/Account/Settings:** proposed labeled top-level navigation. Implement one logical instance per destination or an equivalent stack policy, preserve existing Activity task semantics, and prevent repeated taps from stacking copies. Detail and remote logical page use explicit Back. Android system Back must match visible hierarchy.
3. **Account → login/register → account:** preserve form mode on recreation. Submit shows progress once, prevents duplicate requests, and cancels stale callbacks on lifecycle end. Verification states must not be collapsed into “signed in.”
4. **Settings → select color → navigate/rotate:** existing swatch immediately persists, custom preview does not persist until Apply, Reset commits default. Recreated screens derive semantic tokens from saved preference.
5. **Explore → logical page → registered action → Back:** screen action opens a known logical page, catalog/product/settings/account actions use existing navigation. Cached page can be displayed while refreshing; a failed or unsupported refresh cannot replace good content. Return to directory position.

`onSaveInstanceState`/existing controllers should restore query, selection, form mode and scroll. Passwords must not be written into saved bundles or logs. Rotation cannot reissue stale or duplicate requests; content/state remains associated with its resource key. A top-level navigation change is an implementation proposal requiring regression tests before rollout.

## Responsive and edge behavior

| Scenario | Design rule and review evidence |
| --- | --- |
| 320dp portrait | One product column; 16dp gutters; category chips scroll horizontally; app bar icons retain 48dp targets. [Narrow frame](mockups/index.html#responsive). |
| 390dp portrait | Primary 390 × 844dp frames, 20dp gutters, four destination labels. [Primary frames](mockups/index.html#catalog). |
| Wider phone | Cap readable text/content at 680dp; enlarge gutters/image to 128dp; retain one list interaction and no extra app destinations. Must be checked on actual device. |
| Landscape | Scroll content; keep back and price visible in reading order; hero may occupy less height but must retain its crop/placeholder. [Landscape frame](mockups/index.html#responsive). |
| 130%/200% font | Text uses sp and wraps; card, input and banner heights grow; no fixed-height clipping. [200% form frame](mockups/index.html#responsive). |
| Keyboard and IME | Focused field and error visible above keyboard; resize/inset content; search action triggers current debounce/submit logic, auth Done submits once. Test hardware/software keyboards. |
| Slow/empty/error/offline | Skeleton stays within final geometry. Empty explains current filters and offers clear action. Initial/append retry remain separate; offline cached context is labeled. Remote refresh failure retains last good content. |
| Long text/image error | Titles and descriptions wrap without overlap; image keeps a semantic placeholder and content description. Do not derive product photos from category illustrations as a factual claim. |

## Accessibility contract

- Minimum **48 × 48dp** touch targets for all active controls, including clear, chips, reveal password, back, retry, directory rows and swatches. Visible control boundaries and selected/focused states meet 3:1; selected swatch also has a check and spoken “Selected.”
- Reading order: app bar title/back, page heading, status, search/filters or content, actions, bottom navigation. Mark headings through Android accessibility APIs where available with API 24 fallback. Group product row into one useful announcement (title, category, price, action); do not make the image a duplicate focus target.
- Every form input has a persistent label, input type, hint/example only as supplement, and field-linked error. Password reveal speaks “Show password”/“Hide password” and remains operable at 200% font. Place focus on the first invalid field after failed local validation; server errors use a concise status and retry path without exposing raw payload.
- Announce meaningful state transitions once: results count, empty result, network error, retry completion, verification, and sign-out state. Suppress repeated skeleton/refresh announcements and avoid focus jumps as RecyclerView updates. Retained content is still readable under refresh status.
- Normal text color combinations meet 4.5:1, large text 3:1 and essential nontext 3:1 in the proposed palette; see [measured pairs](DESIGN_SYSTEM.md#measured-contrast). Contrast alone does not establish TalkBack, dynamic type or keyboard usability.

## Later acceptance and performance reproduction

These are **budgets/targets**, not measured results. In Phase 3.2 verify cold-start first useful frame, first catalog result, scroll frame time/jank, image memory and heap after back/forward, and no duplicate requests against recorded traces. Proposed acceptance targets: no input blocking over 100 ms during common navigation; 95% of catalog scroll frames under the display frame budget on the test device; no steady heap growth across 20 list/detail cycles; 10k+ paged products and 100 logical Explore pages keep item count bounded to visible RecyclerView holders. Record device/API, network condition, data size and trace before judging.

Run visual comparisons at API 24 and current API, 320/390/wide portrait, landscape, 100/130/200% font, keyboard open, three-button/gesture navigation, light/dark system modes, each saved accent, offline/slow network, long text and image failures. Test TalkBack focus and announcements, touch targets, color selections, return scroll, API 35 insets and remote manifest updates without reinstall. These are future device checks; the browser mockups and online host gate do not verify them.
