# Diagnostics

Tessera validates theme contrast, markup, references, form controls, accessibility semantics, and site links before returning output. Static `Compiler` methods throw `CompilationException` on authoring errors; live browser renders reject invalid candidates with `ViewException` and keep the last valid DOM. A theme is checked where a backend accepts it and where content sets it: see [Theme contrast](#theme-contrast).

## Try a failing example

- For Java type errors, run `tessera examples show rejected`. The guide pairs each invalid call with a valid parent, styling part or backend and a lookup command.
- For a page that fails validation, run `tessera examples check diagnose`. [Diagnose.java](../examples/static/example/Diagnose.java) prints the rule, source location and fix before compiling the repaired page.
- For unexpected CSS, run `tessera examples check inspect --output inspect-example.html`. [Inspect.java](../examples/static/example/Inspect.java) links the tree and declaration history to a local test page at `inspect-example.html`. Switch tabs to compare the computed weight with the printed declarations.

## Look up a rule

Run `tessera diagnose` to list rule codes. Pass a code or the first line of a formatted
diagnostic to see the check, a correction and the corresponding [rule](rules.md).
The installed CLI works offline, even for a project that fails to compile.

```sh
tessera diagnose duplicate-id
tessera diagnose '[missing-route-fragment] Route "/manual"'
```

## Warn on imported content

Every rule is an error by default. To publish a handbook while its imported chapters still skip heading levels, give the importer and compiler the same `ContentOrigin` handle.

```java
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.diagnostic.ContentOrigin;
import dev.nthings.tessera.diagnostic.EditorialRule;
import dev.nthings.tessera.markdown.Markdown;
import dev.nthings.tessera.page.PageDocument;

var archive = ContentOrigin.named("Handbook archive");
var imported = Markdown.of().withOrigin(archive).parse("reader.md", "# Reader\n\n### Install");
var compiler = Compiler.forPage().withWarning(archive, EditorialRule.HEADING_LEVEL_SKIP);
var result = compiler.compile(PageDocument.of("Reader", imported.body()));
result.warnings().forEach(issue -> System.err.println(issue.format()));
```

A warning points to the heading at `reader.md:3:1`. First-party headings on the same page remain strict.
A fresh origin with the same label, the same filename or a value in front matter cannot grant a warning.
Keep the origin in host code and reuse it in both `SiteProject.compiler()` and `SiteProject.definition()`.
A custom importer can mark each element as it builds it with `Elements.at(archive.at(file, line, column), () -> h3(title))`.
An imported component also marks elements created during expansion. Prebuilt children keep their own origins.
Java source tracking has no effect on the permission. Raw HTML still bypasses validation, so import only trusted documents.

`EditorialRule.HEADING_LEVEL_SKIP` is the only eligible rule. Broken local links, unsafe URLs, duplicate IDs and missing accessible names still block publication. Use `tessera diagnose heading-level-skip` to see the rule and its eligibility.

Successful page and site builds expose `warnings()`. Site warnings follow route declaration order. Use `site.page(path).warnings()` for one route.
If another issue blocks the build, `CompilationException.diagnostics()` includes the warnings collected so far alongside the errors.

## Read a diagnostic

A failed stage reports each independent issue. Print the diagnostics from the exception to see both the problem and the suggested fix.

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
| `severity()` | `Diagnostic.Severity.ERROR` or `Diagnostic.Severity.WARNING` |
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

See [`duplicate-id`](rules.md#duplicate-id), [`conflicting-element-id`](rules.md#conflicting-element-id), [`duplicate-reference-binding`](rules.md#duplicate-reference-binding), [`unbound-reference`](rules.md#unbound-reference), [`duplicate-key`](rules.md#duplicate-key), [`generated-scope-id`](rules.md#generated-scope-id), [`unstable-scope-name`](rules.md#unstable-scope-name), [`cross-root-id`](rules.md#cross-root-id), [`svg-namespace`](rules.md#svg-namespace), [`script-url`](rules.md#script-url), [`invalid-url`](rules.md#invalid-url), [`missing-fragment`](rules.md#missing-fragment), [`missing-command-target`](rules.md#missing-command-target), [`incompatible-command-target`](rules.md#incompatible-command-target), [`foreign-placement`](rules.md#foreign-placement), [`image-alt`](rules.md#image-alt), [`decorative-image`](rules.md#decorative-image), [`image-dimensions`](rules.md#image-dimensions), [`picture-ratio`](rules.md#picture-ratio), [`image-generated-box`](rules.md#image-generated-box), [`frame-placement`](rules.md#frame-placement), [`duplicate-hero-image`](rules.md#duplicate-hero-image), [`social-meta-url`](rules.md#social-meta-url), [`heading-permalink`](rules.md#heading-permalink), [`callback-failure`](rules.md#callback-failure).

### Form controls

See [`initial-value`](rules.md#initial-value), [`initial-checked`](rules.md#initial-checked), [`initial-selection`](rules.md#initial-selection), [`initial-control-conflict`](rules.md#initial-control-conflict), [`control-value`](rules.md#control-value), [`control-checked`](rules.md#control-checked), [`control-selection`](rules.md#control-selection).

See [Set form defaults](components.md#set-form-defaults) and [Bind form values](browser-rendering.md#bind-form-values).

### Widgets, mounts, and sites

See [`empty-content-tabs`](rules.md#empty-content-tabs), [`duplicate-tab`](rules.md#duplicate-tab), [`tab-selection`](rules.md#tab-selection), [`wasm-mount-placement`](rules.md#wasm-mount-placement), [`wasm-activation`](rules.md#wasm-activation), [`script-module-conflict`](rules.md#script-module-conflict), [`unembeddable-module`](rules.md#unembeddable-module), [`invalid-worker-module`](rules.md#invalid-worker-module), [`page-script-conflict`](rules.md#page-script-conflict), [`host-route-conflict`](rules.md#host-route-conflict), [`invalid-redirect`](rules.md#invalid-redirect), [`duplicate-route`](rules.md#duplicate-route), [`file-path-collision`](rules.md#file-path-collision), [`not-found-relative-link`](rules.md#not-found-relative-link), [`missing-route-or-asset`](rules.md#missing-route-or-asset), [`missing-route-fragment`](rules.md#missing-route-fragment), [`duplicate-transition-key`](rules.md#duplicate-transition-key), [`unshared-transition-key`](rules.md#unshared-transition-key).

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

See [`theme-contrast`](rules.md#theme-contrast), [`color-scheme-toggle-locked`](rules.md#color-scheme-toggle-locked).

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

See [`role-name-required`](rules.md#role-name-required), [`role-required-children`](rules.md#role-required-children), [`role-required-attribute`](rules.md#role-required-attribute), [`aria-attribute-not-allowed`](rules.md#aria-attribute-not-allowed), [`landmark-name-unique`](rules.md#landmark-name-unique), [`multiple-main`](rules.md#multiple-main), [`heading-level-skip`](rules.md#heading-level-skip), [`tabindex-positive`](rules.md#tabindex-positive), [`label-target`](rules.md#label-target), [`aria-hidden-focusable`](rules.md#aria-hidden-focusable), [`nested-interactive`](rules.md#nested-interactive).

## Trace Markdown diagnostics

See [`markdown-front-matter`](rules.md#markdown-front-matter).


`diagnostic.location().source()` identifies the Markdown file or supplied source name, line and column. Positions start at one and include front matter. For example, a broken `[link]` after `See ` on line 12 reports `guide.md:12:5`. Links and images use the start of the parsed construct, falling back to its enclosing node when the parser supplies no span.

Invalid YAML fails during `Markdown.parse` with `MarkdownParseException`. Its `diagnostic()` has rule `markdown-front-matter` and maps the YAML parser position to the original document. Compilation errors arrive later through `CompilationException.diagnostics()`. Markdown positions are available without Java source tracking and stay out of HTML.

## Trace elements to Java source

Wrap authoring and compilation in `SourceTracking.run(enabled, work)` to record Java file and line origins while `enabled` is true:

```java
var page =
    SourceTracking.run(
        true,
        () -> Compiler.forPage().withSources(true).compile(PageDocument.of("Home", Elements.main(Elements.h1("Home")))));
```

Tracking adds authoring locations to diagnostics. Only `withSources(true)` includes the captured Java locations in compiled HTML. Application attributes such as `data-src` are preserved in either mode. Elements constructed inside built-in components attribute themselves to the caller line that placed the component. Site compilation propagates tracking automatically to its virtual threads.

Read `PageTree.Tag.source().provenance()` for the Java calls behind a tracked element. Each available call site gives a binary type, member, file and line. A chart keeps the call to `.chart()` as its application site, the shared SVG helper as its renderer and the construction of its plot as its dimensions. Each copy records its own placement. An enclosing application caller helps distinguish calls through the same helper. Declaration locations identify the writer, which may be in the renderer. Missing debug information and objects made outside the capture can leave individual sites unknown.

Inspect a page's linked structure without reading HTML using `Inspector.of(compiler).tree(document)`, which returns the tags, IDs, attributes, component paths, CSS scopes, and source lines (`toText()` formats it). In a trusted showcase checkout, use the [installed CLI](cli.md#inspect-a-trusted-maven-site) to list the routes and inspect one of them.

```sh
tessera routes --resolve
tessera explain /overlays/
```

`tessera inspect` and `tessera serve` include source locations for local development. Stack walking adds per-element overhead. For publication, use `tessera build` without `--sources`.

### Trace live Web Images

For a development build of the showcase, pass `-Dtessera.sources=true` to the Wasm build. Keep debug line numbers and source filenames when compiling Java. The normal build omits instrumentation. A development image contains class names, members and filenames. Keep these builds local. Load bundles on any thread. Compile with `withSources(true)` for local development. Ordinary compilation rejects traced bundles, including cached and embedded ones.

For another project, use the [showcase Maven configuration](../tessera-browser-showcase/pom.xml) as a working example. Run `dev.nthings.tessera.inspect.SourceOverlay` on the application's runtime class path before invoking Native Image. Pass an argument file path followed by the class directories to trace. Use `@path/to/that-file` in place of Native Image's class path arguments. Pass `-Dtessera.sources=true` to the Java process that prepares the file to enable tracing.

The JDK 25 Class-File API copies the instrumented classes to a private jar. The Web Image embeds the site index in the code that uses it. Each image registers sites lazily in the document, so two images can mount together. The normal attribute reconciliation updates references on retained nodes. No sidecar lookup or runtime stack walk is needed. Read a locator with `BrowserSource.from(locator.evaluate(BrowserSource.script()))`. A node without evidence has status `unknown`, even if a parent has a Java source.

## Explain a style

Start with a property you expected to see on a showcase page. This command shows changes to font weight, including the recipe that refines the selected tab.

```sh
tessera styles /navigation/ --property font-weight --overrides
```

The report groups declarations by layer and placement. Find the scope ending in `--demo-tabs]` and its selected tab selector. The recipe in `ShowcaseTabs.java` writes `700` over the built-in `600`. Edit that recipe to change every use of its line variant. To change just one instance, add a later `scopeStyles` call on that instance for the same part.

Drop `--overrides` to see all writes to that property. Use `--key` with a utility class (without the leading dot) or a `data-scope` value from DevTools to see where that CSS came from. The same key can have several placements. The filters compose and can also be used from Java.

```java
var report = Inspector.of(Compiler.forPage()).styles(() ->
    PageDocument.of("Spacing", Elements.main(
        Elements.p("Note").pt(CssLength.px(6)).py(CssLength.px(9)))));
System.out.print(report.forProperty("padding-block-start").toText());
```

The surviving `padding-block: 9px` **cleared** the earlier `padding-block-start: 6px`. Move `pt` after `py` to keep the narrower adjustment. **Replaced** means the same property was written with a different value. **Repeated** means it was written with the same value. These are explanations of the builder's decisions. No declaration is a validation error merely because it overrides another.

Build the page inside the supplier. Inspection tracks calls for the duration of that build and captures the final declarations of prebuilt styles without inventing missing source lines. It does not run style callbacks again. Normal compilation and `SourceTracking.run` alone keep no declaration history.

For rules that survive in different selectors or conditions, compare the paths in emission order. Within Tessera's layers, later layers win for matching normal declarations on the same element. Within a layer, check selector specificity and scope proximity before source order. Use the browser to check active queries, inherited values, animation and external CSS. Trusted stylesheet fragments appear verbatim in the full report and are omitted by property and override filters.

### Trace a whole publication

Use `Inspector.of(compiler).site(project::definition)` when comparing routes. It calls the supplier once. The result pairs `site()` with `styles()`, a map of route paths to declaration histories. Each report contains the shared document declarations and the placements for that route, even when another page uses the same generated CSS class. Tracing every page runs page preparation on the authoring thread. For one route, use `route(project::definition, "/forms")` to keep the remaining routes parallel.

### Follow a theme token

```sh
tessera styles /forms/ --token --control-font-size
```

`report.forToken("--control-font-size")` starts with the configured root theme. It follows `--control-font-size` to `--font-size-sm` and shows each definition once, even in a cycle. It also lists local declarations of either property in the page's component scopes and element utilities. Filters narrow the current report, so follow tokens before narrowing to a key.

A local change to `--font-size-sm` alone leaves an inherited alias computed on the root. Set `Tokens.CONTROL_FONT_SIZE` directly on the control, or apply a local theme to recompute the aliases together. Only whole-value aliases are followed. Calculations such as density-dependent spacing are printed as written. Use `--property --density` to inspect the multiplier separately.

### Compare live styles across widths

Set up the [optional browser tools](cli.md#inspect-layout-and-computed-css), then install the test browsers with `tessera browsers install`. Select exactly one element and a property.

```sh
tessera inspect /navigation/ --selector '[role="tab"][aria-selected="true"]' --property font-weight
tessera inspect /navigation/ --selector '[role="tab"][aria-selected="true"]' --property color --width 390 --width 1440 --engine firefox --state hover
```

The optional flags select widths in CSS pixels (default `1440`), engine (`chromium` or `firefox`) and state (`rest`, `hover` or `focus`). Each width gets a fresh page at 900px height with reduced motion requested. The command serves a temporary local build with source tracking and prints each result in order.

For the selected tab, the browser ranks the selected rule at `700` ahead of the general tab rule at `500`. The Java section shows why `600` never entered that competition. The line variant replaced it with `700` in `ShowcaseTabs.java`. This section includes all placements and conditions for the matching keys, even inactive ones.

### Inspect the cascade in a browser test

With Playwright Java, evaluate the compiler's inspection function on one element of a disposable test page. The script runs only on request. It is never added to published pages.

```java
var tab = page.locator("[role=tab][aria-selected=true]");
var result = BrowserStyleReport.from(tab.evaluate(BrowserStyles.script(), "font-weight"));
System.out.println(result.nodes().getFirst().matches());
System.out.print(result.toText(report)); // Use the StyleReport for this same page.
```

The result has `property`, `computed`, `warnings` and `nodes`. The first node is the target. Each subsequent node is its parent, through the document root. Each has an `element`, a structured `origin` when tracked, its own `computed` value and `matches` in descending author cascade order. For size queries, `sizeContext` adds computed geometry on the parent and nearest grid or flex ancestor. Each match has a CSSOM `path`, `value`, `priority` and a Tessera `key` when recognized. A direct utility match has a `writer` only when its selector, property and normalized value agree with that element’s captured declaration. Conditional, shorthand and scope matches can lack a writer. The separate authored list can contain other placements and inactive rules. A matching ancestor can explain inheritance. A matching ancestor alone doesn't prove the property inherits.

The probe temporarily adds a private custom property to readable CSS rules and a depth marker in an adopted stylesheet. The browser resolves conditions, selector lists, nesting, scope, cascade layers and importance. Removing each winning marker reveals the next contender. Inline declarations are ranked at the front of their importance group without changing the style attribute. The probe removes its markers before returning.

Use a light DOM element and a CSS longhand or custom property. Results cover declarations exposed under that name by the CSSOM. Logical and physical equivalents, some shorthands containing variables, `all`, user and browser styles, shadow trees and pseudo-elements are outside this ranking. Unreadable stylesheets and active animations produce warnings. The first match is the strongest visible author declaration on that node. Reversion, invalid values after substitution, animations and transitions can all make the final computed value differ.

### Find the definition behind a live token

```sh
tessera inspect /navigation/ --selector '[role=tab][aria-selected=true]' --property color --width 390 --width 1440
```

For a direct `var(--name)` value, `result.tokens()` follows the strongest matching declaration, recording the computed token at each use and the node and rule where it was defined. You can inspect a custom property directly as well. If a parent defines `--link: var(--brand)`, a child's local `--brand` cannot change that inherited `--link`. Look at the parent's definition of `--brand` or redeclare `--link` on the child.

The trace handles direct Tessera token names, inheritance and cycles. It leaves expressions and fallbacks intact. It stops at a missing author definition, including a registered property's initial value. For ordinary properties it starts only from a direct match. Inspect an ancestor separately to follow its references. Registrations made by script and conditional registrations can affect inheritance outside the trace.
