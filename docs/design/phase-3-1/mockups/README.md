# Offline visual review index

Open [index.html](index.html) directly in a browser. It loads only local `styles.css`, `mockups.js`, and `assets/`; no server or network is needed. The source is editable, and each board has a state selector. Board controls are visual specimens, not a working shop.

## Primary 390 × 844dp frames

[Catalog](index.html#catalog) · [Product detail](index.html#detail) · [Login](index.html#login) · [Registration](index.html#register) · [Account](index.html#account) · [Settings](index.html#settings) · [Explore directory](index.html#explore) · [Remote page](index.html#remote)

## Additional frames

[Full recovery-state frames](index.html#states): catalog loading, active filter, no matches, cached categories offline, append retry; unavailable detail; pending account sign-out; unsupported remote update. Every primary board's selector exposes further documented variants, including first-page error, end-of-list, image failure, long content, auth errors, reset warning, settings validation, cached directory, 100-page scale specimen, and all remote action types.

[Responsive frames](index.html#responsive): 320dp catalog, 390dp login at 200% type, and 640 × 390dp detail landscape. The frames scroll internally to show content beyond the visible screen.

`assets/current-category-1.png` through `current-category-4.png` are copied from the current server. `assets/concept-*.jpg` are original generated **concept photography** for this approval review. They are not current app assets or API images. The remote page uses the actual current category illustration. See [source/data mapping](../CURRENT_UI_REVIEW.md).

For a source smoke check, run `node docs/design/phase-3-1/mockups/review-check.js` from the repository root. It renders all selectable states into strings and checks local assets; it does not inspect Android runtime behavior.
