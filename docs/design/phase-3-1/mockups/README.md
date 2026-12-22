# Phase 3.1-R offline visual review

Open [index.html](index.html) directly in a browser. It loads only local CSS, JavaScript and image assets. The 32 boards have exact labeled **inner** dp-equivalent viewports and state selectors; selectors do not call the backend. [mockups.js](mockups.js) and [styles.css](styles.css) are editable design source. HTML previews are not Android screenshots or native accessibility evidence.

## Primary 390 × 844dp frames

[Catalog](index.html#catalog) · [Detail](index.html#detail) · [Login](index.html#login) · [Register](index.html#register) · [Account](index.html#account) · [Settings](index.html#settings) · [Explore](index.html#explore) · [Remote page](index.html#remote)

Browser-rendered, labeled PNGs are also in [review/](review/): [catalog](review/catalog-results.png), [detail](review/detail-content.png), [login](review/login-ready.png), [register](review/register-ready.png), [account](review/account-verified.png), [settings](review/settings-default.png), [Explore](review/explore-directory.png), [remote](review/remote-discover.png). Key comparisons: [actual current catalog art](review/catalog-current.png), [category retry with products](review/catalog-category-error.png), [capacity](review/account-capacity.png), [pending sign-out](review/account-pending.png), [failed revocation](review/account-failed.png), [verified with earlier pending](review/account-verified-pending.png), [unsupported without cache](review/remote-unsupported-empty.png), [invalid without cache](review/remote-invalid-empty.png), [exact saturated custom color](review/settings-saturated.png). The PNGs include outer provenance notes.

## Recovery and responsive boards

[States](index.html#states) include catalog category retry while products remain, current versus concept images, valid account with previous pending revocation, capacity block, and remote unsupported/invalid with no cache. Selectors expose all **95** documented variants, including local/HTTP auth errors, retry progress and six saved swatches.

[Responsive](index.html#responsive) includes [320dp catalog](review/responsive-01.png), [470dp catalog](review/responsive-02.png), [200% long-title catalog](review/responsive-03.png), [200% login with keyboard](review/responsive-04.png), [200% register with keyboard](review/responsive-05.png), [200% settings](review/responsive-06.png), [200% long remote text](review/responsive-07.png) and [640 × 390dp landscape detail](review/responsive-08.png). The bezel is outside the named inner viewport. The keyboard is a static space reservation specimen, not a device capture. Scroll inside frames to inspect all controls.

Current API image paths resolve to the four copied `assets/current-category-*.png` illustrations; the four `assets/concept-*.jpg` product photos are original generated **unapproved concept assets**. Their production use needs a separate owner decision and correct product mapping. Catalog sample results show IDs 1–3 of 120; the filtered mug example uses seeded IDs 6, 38, 70, 102. [Source/data mapping](../CURRENT_UI_REVIEW.md) explains both modes.

## Reproduce design checks

From repository root:

```text
node --check docs/design/phase-3-1/mockups/mockups.js
node --check docs/design/phase-3-1/mockups/review-check.js
node --check docs/design/phase-3-1/mockups/contrast-check.js
node docs/design/phase-3-1/mockups/review-check.js
node docs/design/phase-3-1/mockups/contrast-check.js
```

The optional [browser-review.js](browser-review.js) uses Node 24's built-in WebSocket and a local headless Chromium executable, with no repository dependency. On Windows: `node docs/design/phase-3-1/mockups/browser-review.js "C:\Program Files\Google\Chrome\Application\chrome.exe" --capture`. It renders every selector, checks computed geometry/contrast/asset requests and refreshes the 20 review PNGs. This is design-only tooling; backend Node 20 remains unchanged.
