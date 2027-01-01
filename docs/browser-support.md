# Browser support

Tessera requires **JDK 25** and targets current stable **Chromium and Firefox**. Generated pages use modern HTML and CSS features; compatibility with older engines or other browser families is outside the support contract.

## Platform features

Built-in components rely on native browser capabilities for dialogs, popovers, focus management, layout, and navigation, including invoker commands, light-dismiss dialogs, CSS cascade layers, `@scope`, OKLCH colors, subgrid, anchor positioning, and cross-document view transitions.

Where an enhancement is not yet available in an engine, output degrades to usable native behavior:

| Feature | Fallback when unsupported |
| --- | --- |
| Carousel scroll buttons and markers | Native horizontal scrolling remains usable |
| `appearance: base-select` | Native `<select>` presentation applies |
| Scroll-state container queries | Rules inside unsupported queries are skipped; `StickyHeader` falls back to a scroll-driven animation over the first `24px` of scroll when motion is allowed |
| Boxes that scroll on one axis only (`overflow: auto clip`) | The head of a `DataTable` with `stickyHead()` scrolls with its table |
| `:target-current` | Table of contents remains navigable, but does not highlight or follow the section in view |
| Scroll-triggered animations (`animation-trigger`) | Reveal-once tiles render immediately without entry motion |

At the Playwright browser builds pinned in [pom.xml](../pom.xml), Firefox lacks the features above. Scroll-driven animations, `field-sizing`, `sibling-index()`, anchor positioning, `@starting-style`, invoker commands, `linear()` easings (compiled springs), cross-document view transitions, scripts that block rendering, and `content-visibility: auto` work in both engines.

When a reader follows a link to another page of the site, Firefox logs `Skipped ViewTransition due to document being hidden` in the console. The browser reports the [page it leaves](https://github.com/w3c/csswg-drafts/issues/13726), and the transition still runs.

Firefox ignores `::details-content` in the scope of a component. `Accordion` and `TableOfContents` therefore open there without their height transition. To style that pseudo-element yourself, select it in the [document styles](styling.md#style-what-no-component-owns) instead.

Verify pages that rely on progressive enhancements in both Chromium and Firefox using the [browser verification suite](development.md#browser-verification).

## Component scripts

Static pages load JavaScript only when a page includes a component that requires a script. Built-in portable widgets declare their bundled ES modules automatically during static compilation; custom components can register additional scripts via [`DocumentContext.contributeScript`](documents.md#contribute-a-page-script).

A bundled script adds behavior that Chromium and Firefox do not both provide. When both ship a native equivalent, the script gives way to it. For now `ContentTabs` and tooltips need theirs, because Firefox has neither `focusgroup` nor `interestfor`.

Modules are deduplicated once per page and packaged according to the page's [output mode](sites.md#choose-an-output-mode). Browser roots do not load static component modules. They run copy buttons, color scheme pickers and tooltips themselves; use [live adapters](browser-rendering.md#adapt-portable-widgets) for the other widgets.

| Component | Bundled ES module | Responsibility |
| --- | --- | --- |
| `ContentTabs` | `tessera-tabs.js` (`<tessera-tabs>`) | Sync panel selection through `aria-controls`; select the tab whose closed panel (`hidden="until-found"`) a search or a link reaches; manage Arrow Left, Arrow Right, Home, and End focus |
| `SearchPalette` | `tessera-search.js` (customized `<dialog>`) | Filter rendered links or [search a site index](sites.md#add-navigation-and-search), mark matches with the CSS Custom Highlight API, move result focus, and handle shortcuts |
| `ColorSchemeToggle`, `ColorSchemeSelect` | `tessera-color-scheme.js` (`<tessera-color-scheme>`) | Restore the choice saved in `localStorage` before the first paint; set the root's `data-color-scheme` to the next or selected choice (system, light, and dark by default); follow other tabs; change the scheme in a view transition when `animated()` |
| `Dropdown` with command or custom items | `tessera-menu.js` (`<tessera-menu>`) | Return focus to the menu button after a dialog opened from the menu closes |
| `CopyButton` (and `CodeControls.copyButton()`) | `tessera-copy.js` | Copy `data-tessera-copy` text via the clipboard API and announce results in the adjacent live region |
| `CodeControls.wrapButton()` | `code-controls.js` | Toggle line wrapping in the listing |
| `Carousel` with external controls | `tessera-carousel.js` | Handle `--tessera-carousel-prev` and `--tessera-carousel-next` invoker commands and sync button disabled state |
| Elements with `tooltip` | `tessera-tooltip.js` | Show the tooltip popover on hover and focus, keep it open while the pointer is over it, and hide it on Escape |

The tabs, menu, search, and color scheme modules listen on their own host element, so those listeners go away with it. The search module also listens on the document for the shortcuts of its triggers, and the color scheme module on the window for a choice made in another tab. The copy module listens for clicks on the document and leaves those that a browser root handled. The tooltip module listens for Escape on the document while a tooltip is shown. Native `<dialog>` behavior handles opening, focus trapping, and dismissal.

## Verification boundary

CI runs against the Chromium and Firefox builds bundled with the Playwright version pinned in [pom.xml](../pom.xml). Updating Playwright and re-checking stable browser releases is part of maintaining the support contract; a green run verifies the pinned builds rather than every installed browser version.

The opt-in `wasm` Maven profile builds and tests the [experimental browser rendering backend](browser-rendering.md), in a CI job of its own. [Threads](browser-rendering.md#wait-in-a-thread) there need WebAssembly JavaScript Promise Integration, which current Chromium and Firefox have.
