# Diagnostics

Tessera validates theme contrast, markup, references, form controls, accessibility semantics, and site links before returning output. Static `Compiler` methods throw `CompilationException` on authoring errors; live browser renders reject invalid candidates with `ViewException` and keep the last valid DOM. A theme is checked where a backend accepts it and where content sets it: see [Theme contrast](#theme-contrast).

## Try a failing example

- For Java type errors, run `just check-example rejected`. It checks the rejected calls against javac and prints a valid parent, styling part or backend for each one.
- For a page that fails validation, run `just check-example diagnose`. [Diagnose.java](../examples/static/example/Diagnose.java) prints the rule, source location and fix before compiling the repaired page.
- For unexpected CSS, run `just check-example inspect`. [Inspect.java](../examples/static/example/Inspect.java) links the tree and declaration history to a local test page at `target/inspect-example.html`. Switch tabs to compare the computed weight with the printed declarations.

## Look up a rule

Run `just api rules` to list rule codes. Pass a code or the first line of a formatted
diagnostic to see the check, a correction and the matching line of this guide.
These lookups work without Maven or a JDK.

```sh
just api duplicate-id
just api '[missing-route-fragment] Route "/manual"'
```

## Read a diagnostic

`compile(...)` collects every error before throwing `CompilationException`. Read the collected diagnostics from the exception:

```java
try {
  SiteWriter.writeToDirectory(Compiler.forSite().compile(site), out);
} catch (CompilationException failure) {
  failure.diagnostics().forEach(d -> System.err.println(d.format()));
}
```

The exception message prints the complete formatted report:

```text
Compilation failed with 1 error:
[role-name-required] Route "/settings", page "Settings" > toolbar[toolbar] > <button id="toolbar--save">: <button> has no accessible name
  Fix: Add .ariaLabel(...) or .ariaLabelledBy(...), or readable content.
```

| Accessor | Meaning |
| --- | --- |
| `rule()` | Stable rule code identifying the check |
| `message()` | What failed validation |
| `fix()` | Actionable correction |
| `location()` | Optional route, page title, component path, element tag, DOM ID, and source position |
| `firstOccurrence()` | Earlier declaration for a duplicate, or `null` when unavailable |

For duplicate DOM IDs, reference bindings, sibling keys, transition names and site routes,
`location()` still points at the later declaration. Use `firstOccurrence()` to navigate back
to the original. Enable [Java source tracking](#trace-elements-to-java-source) while building
the content to include file positions. Formatted output shows both locations when they differ.

Standalone pages omit routes from locations, and site-level file collisions and theme diagnostics omit both route and page. Deferred, head, and document-end content retains the component path that registered it.

### Repair a broken link

For a misspelled local destination, check `fix()` for a suggested registered path or DOM ID.
For example, a link to `/guide#instal` can suggest the ID `install` on the guide page.
The check follows redirects before comparing fragments. Suggested names are decoded, so
keep URL encoding when editing the link. Tessera leaves the original error in place.
It omits guesses for ties, very short or long inputs, and large candidate sets.

## Understand validation stages

The theme is checked before any stage, when the `Compiler` is created. The compiler collects all independent diagnostics within the failing stage and emits no HTML when a stage fails:

| Stage | Scope and ordering |
| --- | --- |
| 1. Site paths | Checks duplicate routes and registered or reserved file collisions before preparing pages; a standalone page skips this stage |
| 2. Page preparation | Checks identity, references, images, markup, controls, widgets, accessibility, and URL syntax; site failures are ordered by route declaration |
| 3. Site validation | Runs after all pages prepare; checks cross-route links, fragments, shared transition keys, and generated asset collisions |

Ambiguous duplicate bindings and unresolved references are excluded from target-dependent checks to prevent cascading noise. Cross-route link diagnostics report the first location where a broken URL appears on a page. See [Compiler internals](compiler.md#coordinate-a-site) for the complete stage machine.

Exceptions thrown inside application callbacks (`expand`, `configureScope`, `late`, `atDocumentEnd`) propagate directly with a suppressed `CompilationException`, or `ViewException` in a browser root, adding component context. Trusted [`Documents.rawHtml(...)`](documents.md#mix-portable-and-document-content) bypasses validation.

## Rule reference

### Identity, markup, and security

| Rule | Reported when | How to fix it |
| --- | --- | --- |
| `duplicate-id` | Two elements on the same page or root bind the same DOM ID | Compare `firstOccurrence()` with `location()`. Give repeated scopes distinct `scopeId` values or use different local ids. |
| `conflicting-element-id` | Multiple named `ElementRef` bindings on one element request different DOM IDs | Bind one named ref and get additional handles with `element.ref()`. |
| `duplicate-reference-binding` | One `ElementRef` is bound to more than one element | Allocate a separate `ElementRef` for each target and reuse it only in references. |
| `unbound-reference` | An attribute, command, or outline targets an `ElementRef` that is never bound | Apply `.id(ref)` to the intended target using the same ref instance. |
| `duplicate-key` | Two sibling elements, components, or effects in the same parent share a key | Choose a stable item identifier unique among this parent's children. |
| `generated-scope-id` | Keyed content sits inside a scope whose `scopeId()` was generated from encounter order | Set `.scopeId(...)` on enclosing scoped builders or implement `Scope.scopeId()`. |
| `unstable-scope-name` | An anonymous `Scope` omits `scopeName()` | Use a named class or return a stable name from `scopeName()`. |
| `cross-root-id` | A browser root introduces a DOM ID already owned by the host element or external document markup | Use `ElementRef.scoped(...)` inside the root and reserve the host id for the mount. |
| `svg-namespace` | An SVG shape sits outside `<svg>`, or an HTML element sits inside `<svg>` | Place shapes inside SVG and move HTML outside the SVG namespace. |
| `script-url` | A `javascript:` URL appears in `href`, `xlink:href`, `src`, `srcset`, `imagesrcset`, `action`, `formaction`, `poster`, or `data`, or an `<iframe>` `src` holds a `data:` URL (checked case-insensitively) | Remove executable URLs and use a trusted resource URL or a live event handler. |
| `invalid-url` | A URL in `href`, `src`, `poster`, `srcset` or `imagesrcset`, or on a site a root-relative one in `CssImage.url`, cannot be parsed | Check the URL syntax and percent-encode literal spaces and percent signs. |
| `missing-fragment` | A same-page `#fragment` link does not match any DOM ID on the page | Use `.href(ref)` with the bound reference or match the exact DOM id. |
| `missing-command-target` | A command targets a missing element | Bind the command's target ref to a rendered control. |
| `incompatible-command-target` | A built-in command targets an incompatible element | Match the command to its required host, such as a dialog for a modal command. |
| `foreign-placement` | A place made by `Live.compose` or `Documents.compose` is used outside the layout of that composition | Return the placed content inside the same composition that called `place`. |
| `image-alt` | An image lacks an `alt` attribute | Supply meaningful text through `Image.of(src, alt)` for informative images. |
| `decorative-image` | Empty alternative text lacks presentation or hidden semantics | For decorative markup use empty alt text and `.ariaHidden(true)`. Otherwise provide descriptive text. |
| `image-dimensions` | An image lacks dimensions, an aspect ratio or an explicit opt-out | Reserve space with `.dimensions(width, height)` or `.aspectRatio(...)`. Use `.unknownDimensions()` only when necessary. |
| `picture-ratio` | The fallback of a `<picture>` with sources has a CSS `aspect-ratio` without an `object-fit` that crops or fits the artwork. See [Change composition with the viewport](sites.md#change-composition-with-the-viewport) | Choose a fitting mode such as `.objectFit(ObjectFit.COVER)` when cropping. |
| `image-generated-box` | An `<img>` has `before` or `after` styles, including those of `Layout.backdrop` and `Layout.overlay`. See [Decorate a host](styling.md#decorate-a-host) | Put the decoration on a wrapper around the image. |
| `frame-placement` | A direct child of a `Layout.frame` or its band has no placement, or text sits there without an element. See [Place every child](styling.md#place-every-child) | Choose a frame placement for each direct child and wrap bare text in an element. |
| `duplicate-hero-image` | More than one `HeroImage` is placed on the same page | Keep one `HeroImage` and use `Image` for the other pictures. |
| `social-meta-url` | A `SocialMeta` image is not a valid URL, or is relative on a page without an absolute URL | Supply an absolute image URL or set the site origin with `withBaseUrl`. |
| `heading-permalink` | A `Heading` asks for a permalink without an anchor set by `id(...)` | Bind the heading's anchor with `.id(...)` before requesting the permalink. |
| `callback-failure` | An expansion or styling callback throws; attached as a suppressed diagnostic to the original exception | Inspect the original exception and its suppressed diagnostic for the failing component. |

### Form controls

| Rule | Reported when | How to fix it |
| --- | --- | --- |
| `initial-value` | `initialValue` is set on an unsupported host, such as a file input or multiple select | Use `initialValue` for a text control or single select. For multiple selections use `initialSelectedValues`. |
| `initial-checked` | `initialChecked` is set outside a checkbox or radio input | Apply `initialChecked` to a checkbox or radio input. |
| `initial-selection` | `initialSelectedValues` is set outside a multiple select, or raw HTML prevents option matching | Use `initialSelectedValues` on a multiple select with typed options. |
| `initial-control-conflict` | A typed default conflicts with a generic attribute, authored textarea text, or an option's `selected` attribute | Choose one source of defaults and remove competing attributes or text. |
| `control-value` | A live value binding or change callback uses an incompatible host | Bind the value of a supported input, textarea or single select. |
| `control-checked` | A checked binding or change callback uses an incompatible host | Use `bindChecked` on a checkbox or radio input. |
| `control-selection` | A multiple-selection binding or change callback uses an incompatible host | Use `bindSelectedValues` on a multiple select. |

See [Set form defaults](components.md#set-form-defaults) and [Bind form values](browser-rendering.md#bind-form-values).

### Widgets, mounts, and sites

| Rule | Reported when | How to fix it |
| --- | --- | --- |
| `empty-content-tabs` | `ContentTabs` has no tabs | Add at least one `.tab(key, label, content)`. Run `just check-example diagnose`. |
| `duplicate-tab` | Two tabs in one `ContentTabs` share a key | Choose a unique tab key and check for collisions after id sanitization. |
| `tab-selection` | A static or live tab selection names an absent or disabled tab, or a live binding is empty while an enabled tab exists | Select an enabled tab by its key and update the selection when tabs change. |
| `wasm-mount-placement` | A `Documents.wasmMount(...)` sits in `<head>`, inside another mount, or inside a non-host container | Move each mount to an independent body container outside other mounts. |
| `script-module-conflict` | Page scripts of one page import two different `ScriptModule` sources under one name | Share one module definition or give different sources separate names. |
| `unembeddable-module` | Under inline output, a vendored module computes the path of a file it loads, names a file it does not contain, or loads by URL a script that loads other files | Use external output and include every file the script loads. |
| `page-script-conflict` | A page registers different source or imports under one script ID | Reuse one script definition per id or give distinct scripts different ids. |
| `host-route-conflict` | An endpoint or redirect overlaps another handler, page or file | Give each dynamic endpoint, redirect and static resource a separate path. |
| `invalid-redirect` | A redirect targets a path no page, file or endpoint answers | Target a published page, file or endpoint directly. |
| `duplicate-route` | Two `SiteRoute` entries declare the same normalized path | Compare the page titles at both locations and change one normalized route path. |
| `file-path-collision` | Two outputs claim the same URL or file, or a file is also needed as a directory | Move one output and check each parent directory for competing file paths. |
| `not-found-relative-link` | The page at `/404.html` links relative to its own URL instead of from `/` | Start internal paths with `/` so they work at any depth. |
| `missing-route-or-asset` | An internal link or root-relative style image has no registered destination | Check the resolved path against registered routes, assets and dynamic endpoints. |
| `missing-route-fragment` | An internal link names an absent anchor on its destination page | Check the destination page's DOM ids after redirects and scope prefixes. |
| `duplicate-transition-key` | A transition name occurs twice on one page | Use a distinct transition name per element on the page, even for different classes. |
| `unshared-transition-key` | A transition key appears on fewer than two site routes | Give the corresponding element on another route the same name and transition class. |

### Theme contrast

A backend checks each `Theme` it receives, before anything renders, and each one that content sets:

| Backend | Entry point | A failing theme |
| --- | --- | --- |
| Static compiler | `Compiler.forSite().withTheme(theme)` or `Compiler.forPage().withTheme(theme)` | Throws `CompilationException` with one `theme-contrast` diagnostic per failing pair and scheme. |
| Browser root | `BrowserRoot.mount(host, view, theme)` | Throws `IllegalArgumentException` listing the same diagnostics. Inside a `BrowserEntry` mount it is reported as a failed mount in the browser console, and the host keeps its fallback content. |
| Either | `theme(theme)` on an element or scope | Reports the same diagnostics once per theme, at the element or scope, together with the other problems of the page or live render. |

```text
[theme-contrast] the solid accent label color (#ffffff) on --accent-primary (#008c2f) has a contrast ratio of 4.36:1 in the light scheme, below the WCAG AA minimum of 4.5:1 for text in accent solid buttons and badges
  Fix: To reach 4.5:1 in the light scheme, darken --accent-primary. Use CssColor.lightDark(light, dark) to give a token separate light and dark values.
```

| Rule | Reported when | How to fix it |
| --- | --- | --- |
| `theme-contrast` | A text color that built-in components draw falls below 4.5:1 (WCAG 2.2 SC 1.4.3, level AA) on its surface in any active color scheme of the theme | Adjust the reported token in the failing scheme and recheck with `ThemeContrast.check(theme)`. |
| `color-scheme-toggle-locked` | A page places `ColorSchemeToggle` or `ColorSchemeSelect` while the compiler theme is locked to `ColorScheme.LIGHT` or `ColorScheme.DARK` | Allow both schemes in the theme or remove the switcher. |

`Compiler.withTheme(...)` checks all built-in pairs eagerly, including `SYNTAX_*` tokens and table of contents tints, so adding a `CodeBlock` or `TableOfContents` later cannot silently introduce a contrast failure. For any opaque color, `contrast-color()` always reaches at least `4.58:1` (`sqrt(21)`), so solid tones remain readable automatically; checks focus on text tokens, translucent fills, and tinted surfaces.

The check covers the text and surface pairs built-in components draw from color tokens:

| Text | Surfaces |
| --- | --- |
| `TEXT_PRIMARY`, `TEXT_MUTED`, `CONTROL_FG` | `SURFACE_CANVAS` and `SURFACE_CARD`; `SURFACE_SUBTLE` for primary and muted text |
| `ACCENT_TEXT` (active tabs, pager links, eyebrows) | `SURFACE_CANVAS`, `SURFACE_CARD`, and `SURFACE_SUBTLE` |
| Each `Tone.textColor()` (`ACCENT_TEXT`, `STATUS_*_TEXT`) | `SURFACE_CANVAS` and `SURFACE_CARD` |
| Each `Tone.onSolid()` label color | The tone's solid fill (`ACCENT_PRIMARY`, `STATUS_*`) |
| `SURFACE_CARD` | Solid neutral fills of `TEXT_PRIMARY` (buttons) and `TEXT_MUTED` (badges) |
| The text each tinted surface carries | Every tinted surface, in every tone that paints it, over each surface beneath it |

Built-in components paint their tinted surfaces from one set of recipes, and the check measures exactly those recipes, so the two cannot drift:

| Tinted surface | Recipe | Text checked |
| --- | --- | --- |
| Tinted badges | Tone color at 14% over the canvas or a card | `Tone.textColor()` |
| Outline and ghost buttons on hover | Tone color at 12% over the canvas or a card | `Tone.textColor()` |
| `highlight(tone)`, any tone | Tone color at 24% over the canvas or a card | `TEXT_PRIMARY` |
| Current table of contents entry | Accent at 24% over the canvas or a card | `ACCENT_TEXT` |
| Callouts | Tone color mixed 14% into `SURFACE_CARD` | `CONTROL_FG` |
| Inserted and deleted code lines | Success or danger at 16% over `SURFACE_CARD` | `STATUS_SUCCESS_TEXT`, `STATUS_DANGER_TEXT` |
| Highlighted code lines | Accent at 15% over `SURFACE_CARD` | `TEXT_PRIMARY` |
| Invalid form fields | Danger mixed 8% into `SURFACE_CARD` | `TEXT_PRIMARY` |
| Highlight sections | Accent mixed 6% into `SURFACE_CARD` | `TEXT_PRIMARY`, `TEXT_MUTED`, `ACCENT_TEXT` |
| `StepList` numbers | Accent mixed 20% to 60% into `SURFACE_SUBTLE`, both ends checked | `TEXT_PRIMARY` |

Non-text indicators such as focus rings, borders, and switch tracks use `ACCENT_PRIMARY`. Non-neutral solid tones choose their label color through CSS `contrast-color()`, so any opaque brand fill automatically pairs with white or black text. The translucent `StickyHeader` surface is not checked, because the page content scrolling beneath it is unknown.

Colors resolve the way the browser computes them: token aliases follow the theme, `light-dark()` picks the scheme's branch, and `sameHue`, `color-mix()`, and `contrast-color()` are evaluated in OKLab, OKLCH, and sRGB. Translucent colors composite over the layers beneath them, and colors outside the sRGB gamut clip per channel. Ratios use WCAG 2.x relative luminance and print truncated to two decimals, so a failing pair never prints as `4.50:1`. The check skips a pair, rather than guessing, when a color depends on the page: `currentColor`, a token the theme does not define, a cycle of token aliases (or a token that follows one), or a `color-mix()` weight that is not a plain percentage.

Fix a failure by adjusting the named token for the reported scheme. For dual-scheme themes (`ColorScheme.LIGHT_DARK`), use `CssColor.lightDark(light, dark)` so each scheme gets its own lightness; single-scheme themes (`Theme.withColorScheme(ColorScheme.DARK)` or `ColorScheme.LIGHT`) are checked only against their active scheme. Call `ThemeContrast.check(theme)` to inspect a theme without a backend, such as in a unit test. A `Theme` is immutable, so checking it again returns the same list.

### Accessibility rules

Use [typed roles and states](components.md#declare-roles-and-accessibility-states) to declare semantics. Role-specific checks apply to explicit roles and recognized native elements. Names are not required inside `aria-hidden` subtrees. A form field takes its name from a `<label>`, an ARIA label, or a `title`; a placeholder does not count, because it disappears once the field has a value. The outline rules (`landmark-name-unique`, `multiple-main`, and `heading-level-skip`) and `missing-fragment` apply only to static pages, and dialogs, popovers, and `aria-hidden` subtrees are not part of the page outline.

| Rule | Reported when | How to fix it |
| --- | --- | --- |
| `role-name-required` | A declared role that requires an accessible name, or a native link, `<button>`, form field, `<iframe>`, `<dialog>`, or heading, has none | Provide visible text, `.ariaLabel(...)` or `.ariaLabelledBy(...)` as appropriate for the control. |
| `role-required-children` | A role such as `tablist`, `list`, `listbox`, `menu`, or `tree` lacks required owned roles | Add a child with the role listed in the diagnostic or change the parent role. |
| `role-required-attribute` | A declared role lacks a required state (`aria-checked`, `aria-level`, `aria-valuenow`, `aria-selected`) not provided natively | Set the required state using the matching typed ARIA setter. |
| `aria-attribute-not-allowed` | An ARIA attribute is neither global nor valid on the declared role | Remove the unsupported state or use the appropriate native control. |
| `landmark-name-unique` | Repeated landmarks of the same kind lack distinct accessible names | Give repeated landmarks distinct names using `.ariaLabel(...)` or `.ariaLabelledBy(...)`. |
| `multiple-main` | A page contains more than one `main` landmark | Keep one main landmark and use sections for subdivisions. |
| `heading-level-skip` | Heading levels jump by more than one in document order | Choose the next heading level in document order and style its size separately. |
| `tabindex-positive` | A positive `tabindex` disrupts natural keyboard focus order | Order controls in the DOM and use `.tabIndex(0)` only for a custom focusable element. |
| `label-target` | A `<label>` targets a non-labellable element | Point `.labelFor(ref)` at the actual control or use `Field.of(label, control)`. |
| `aria-hidden-focusable` | An `aria-hidden="true"` subtree contains a focusable control in the tab order | Remove hidden semantics from interactive content or remove focusability from a decoration. |
| `nested-interactive` | A link or `<button>` contains interactive content, such as another link, a form control or an element with a `tabindex` | Make interactive controls siblings and keep each action on its own element. |

## Trace Markdown diagnostics

| Rule | Reported when | How to fix it |
| --- | --- | --- |
| `markdown-front-matter` | A Markdown document has invalid YAML front matter | Correct the YAML at the file, line and column in the parse diagnostic. |


`diagnostic.location().source()` identifies the Markdown file or supplied source name, line and column. Positions start at one and include front matter. For example, a broken `[link]` after `See ` on line 12 reports `guide.md:12:5`. Links and images use the start of the parsed construct, falling back to its enclosing node when the parser supplies no span.

Invalid YAML fails during `Markdown.parse` with `MarkdownParseException`. Its `diagnostic()` has rule `markdown-front-matter` and maps the YAML parser position to the original document. Compilation errors arrive later through `CompilationException.diagnostics()`. Markdown positions are available without Java source tracking and never generate `data-src`.

## Trace elements to Java source

Wrap authoring and compilation in `SourceTracking.run(enabled, work)` to record Java file and line origins while `enabled` is true:

```java
var page =
    SourceTracking.run(
        true,
        () -> Compiler.forPage().compile(PageDocument.of("Home", Elements.main(Elements.h1("Home")))));
```

When enabled, emitted HTML elements carry `data-src="Page.java:42"` attributes and diagnostics include the exact Java source line. Elements constructed inside built-in components attribute themselves to the caller line that placed the component. Site compilation propagates tracking automatically to its virtual threads.

Inspect a page's linked structure without reading HTML using `PageTree.of(document)`, which returns the tags, IDs, attributes, component paths, CSS scopes, and source lines (`toText()` formats it). On the showcase:

```sh
just demo
just explain /overlays/
```

`just demo` enables source tracking automatically. Stack walking adds per-element overhead, so keep tracking off in production, for example by passing a command-line flag as `enabled`.

## Explain a style

Start with a property you expected to see on a showcase page. This command shows changes to font weight, including the recipe that refines the selected tab.

```sh
just styles /navigation/ --property font-weight --overrides
```

The report groups declarations by layer and placement. Find the scope ending in `--demo-tabs]` and its selected tab selector. The recipe in `ShowcaseTabs.java` writes `700` over the built-in `600`. Edit that recipe to change every use of its line variant. To change just one instance, add a later `scopeStyles` call on that instance for the same part.

Drop `--overrides` to see all writes to that property. Use `--key` with a utility class (without the leading dot) or a `data-scope` value from DevTools to see where that CSS came from. The same key can have several placements. The filters compose and can also be used from Java.

```java
var report = Compiler.forPage().explainStyles(() ->
    PageDocument.of("Spacing", Elements.main(
        Elements.p("Note").pt(CssLength.px(6)).py(CssLength.px(9)))));
System.out.print(report.forProperty("padding-block-start").toText());
```

The surviving `padding-block: 9px` **cleared** the earlier `padding-block-start: 6px`. Move `pt` after `py` to keep the narrower adjustment. **Replaced** means the same property was written with a different value. **Repeated** means it was written with the same value. These are explanations of the builder's decisions. No declaration is a validation error merely because it overrides another.

Build the page inside the supplier. Inspection tracks calls for the duration of that build and captures the final declarations of prebuilt styles without inventing missing source lines. It does not run style callbacks again. Normal compilation and `SourceTracking.run` alone keep no declaration history.

For rules that survive in different selectors or conditions, compare the paths in emission order. Within Tessera's layers, later layers win for matching normal declarations on the same element. Within a layer, check selector specificity and scope proximity before source order. Use the browser to check active queries, inherited values, animation and external CSS. Trusted stylesheet fragments appear verbatim in the full report and are omitted by property and override filters.

### Follow a theme token

```sh
just styles /forms/ --token --control-font-size
```

`report.forToken("--control-font-size")` starts with the configured root theme. It follows `--control-font-size` to `--font-size-sm` and shows each definition once, even in a cycle. It also lists local declarations of either property in the page's component scopes and element utilities. Filters narrow the current report, so follow tokens before narrowing to a key.

A local change to `--font-size-sm` alone leaves an inherited alias computed on the root. Set `Tokens.CONTROL_FONT_SIZE` directly on the control, or apply a local theme to recompute the aliases together. Only whole-value aliases are followed. Calculations such as density-dependent spacing are printed as written. Use `--property --density` to inspect the multiplier separately.

### Compare live styles across widths

Install the test browsers with `just browsers`. Select exactly one element and a property.

```sh
just inspect /navigation/ '[role="tab"][aria-selected="true"]' font-weight
just inspect /navigation/ '[role="tab"][aria-selected="true"]' color 390,1440 firefox hover
```

The optional arguments are widths in CSS pixels (default `1440`), engine (`chromium` or `firefox`) and state (`rest`, `hover` or `focus`). Each width gets a fresh page at 900px height with reduced motion requested. The command serves a temporary local build with source tracking and prints each result in order.

For the selected tab, the browser ranks the selected rule at `700` ahead of the general tab rule at `500`. The Java section shows why `600` never entered that competition. The line variant replaced it with `700` in `ShowcaseTabs.java`. This section includes all placements and conditions for the matching keys, even inactive ones.

### Inspect the cascade in a browser test

With Playwright Java, evaluate the compiler's inspection function on one element of a disposable test page. The script runs only on request. It is never added to published pages.

```java
var tab = page.locator("[role=tab][aria-selected=true]");
var result = BrowserStyleReport.from(tab.evaluate(BrowserStyles.script(), "font-weight"));
System.out.println(result.nodes().getFirst().matches());
System.out.print(result.toText(report)); // Use the StyleReport for this same page.
```

The result has `property`, `computed`, `warnings` and `nodes`. The first node is the target. Each subsequent node is its parent, through the document root. Each has an `element`, optional `source` from `data-src`, its own `computed` value and `matches` in descending author cascade order. Each match has a CSSOM `path`, `value`, `priority` and a Tessera `key` when recognized. A matching ancestor can explain inheritance. A matching ancestor alone doesn't prove the property inherits.

The probe temporarily adds a private custom property to readable CSS rules and a depth marker in an adopted stylesheet. The browser resolves conditions, selector lists, nesting, scope, cascade layers and importance. Removing each winning marker reveals the next contender. Inline declarations are ranked at the front of their importance group without changing the style attribute. The probe removes its markers before returning.

Use a light DOM element and a CSS longhand or custom property. Results cover declarations exposed under that name by the CSSOM. Logical and physical equivalents, some shorthands containing variables, `all`, user and browser styles, shadow trees and pseudo-elements are outside this ranking. Unreadable stylesheets and active animations produce warnings. The first match is the strongest visible author declaration on that node. Reversion, invalid values after substitution, animations and transitions can all make the final computed value differ.

### Find the definition behind a live token

```sh
just inspect /navigation/ '[role=tab][aria-selected=true]' color 390,1440
```

For a direct `var(--name)` value, `result.tokens()` follows the strongest matching declaration, recording the computed token at each use and the node and rule where it was defined. You can inspect a custom property directly as well. If a parent defines `--link: var(--brand)`, a child's local `--brand` cannot change that inherited `--link`. Look at the parent's definition of `--brand` or redeclare `--link` on the child.

The trace handles direct Tessera token names, inheritance and cycles. It leaves expressions and fallbacks intact. It stops at a missing author definition, including a registered property's initial value. For ordinary properties it starts only from a direct match. Inspect an ancestor separately to follow its references. Registrations made by script and conditional registrations can affect inheritance outside the trace.
