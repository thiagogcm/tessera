# Documents

Compose static HTML pages that need document-level capabilities: head contributions, deferred overlays, late callbacks, document outlines, footnotes, hero image preloads, and page scripts.

Document APIs live in `tessera-compiler` under `dev.nthings.tessera.document` and `dev.nthings.tessera.document.components`. Every document builder takes one content type, `dev.nthings.tessera.core.DocumentContent`, and portable `IntoElement` content is already `DocumentContent`, so elements, components and scopes go into document builders as they are. Portable builders never accept `DocumentContent`, keeping portable components reusable in [browser roots](browser-rendering.md).

## Mix portable and document content

A `PageDocument` body is any `DocumentContent`, portable or not. To mix portable markup with document-only children, wrap a portable `TagElement` with `DocumentElement.of(...)`:

```java
var engine = Footnote.of("latest Chromium and Firefox.");
var body =
    DocumentElement.of(
        Elements.main(Elements.h1("Guide")),
        DocumentElement.of(Elements.p("Supported engines"), engine.reference()),
        Documents.deferred(Modal.of("Help").scopeId("help"), 10));
```

Use `DocumentElement.of(host, first, second)` when the children are ready together. It has the same effect as `DocumentElement.of(host).children(first, second)`. For a collection or stream, use `.children(...)`.

In Kotlin, `hosts.map(DocumentElement::of)` infers the one-argument overload. When storing the reference on its own, give it a type with `val wrap: (TagHost) -> DocumentElement = DocumentElement::of`.

Configure the host and bind any refs before calling `DocumentElement.of(host)`. It captures the attributes, styles, refs and child list at that call. Existing child objects remain shared. Added document children follow them, and `Documents.late` still runs during expansion. Wrap the host again to include later edits. Passing a portable tag directly as a child keeps that tag until expansion.

Run `tessera examples check capture` to see [two wrappers made from one host](../examples/static/example/Capture.java).

| Need | Document API |
| --- | --- |
| Wrap a portable element to hold document children | `DocumentElement.of(tag).child(...)` |
| Group document siblings without a wrapper | `Documents.fragment(...)` |
| Move content to the end of `<body>` while keeping its lexical ID scope | `Documents.deferred(content, priority)` |
| Resolve content after body expansion finishes | `Documents.late(context -> ...)` |
| Emit pre-sanitized HTML verbatim | `Documents.rawHtml(trustedHtml)` |
| Emit a `<script>` element with trusted source | `Documents.script(type, source)` |
| Mount a compiled WebAssembly bundle with static fallback | `Documents.wasmMount(id, view, bundle, fallback)`, with a [`WasmActivation`](browser-rendering.md#choose-when-the-application-starts) to delay the download |

### Placement order and trust boundaries

- **Deferred content**: `Documents.deferred(content, priority)` expands in its lexical identity scope and emits at the end of `<body>`. Lower priority numbers come first (default `0`), and equal priorities keep placement order. Use it for modals, drawers, and search palettes that should sit outside constrained ancestors.
- **Late callbacks**: `Documents.late(context -> ...)` resolves first in, first out after body expansion completes, before document-end sections and head contributions. Use it when content depends on data collected from the rest of the body, such as headings. Inside a document-end section, a late callback runs after the other sections are expanded.
- **Raw HTML and inline scripts**: `Documents.rawHtml(...)` bypasses escaping and compiler validation of IDs, links, and accessibility. Pass only trusted, pre-sanitized HTML; use `text(...)` for user-controlled input. `Documents.script(type, source)` escapes `</script` sequences in `source` but does not validate script code.
- **Document sections**: A portable `Section` accepts only portable children. Wrap it with `DocumentSection.of(section, ...)` when its body includes footnotes or other document content.

### Place document content in portable components

`Card`, `Callout`, and other portable components accept only portable children. `Documents.compose` builds a portable layout and passes it a placer, whose `place(...)` turns document content into a portable child:

```java
var notice =
    Documents.compose(
        at -> Card.of("Notice").body(at.place(Documents.rawHtml(trustedHtml))));
```

The placed content expands where it appears, in the ID scope of that place. Call `place` while the callback builds the layout, and return the place in that layout; a place used anywhere else reports `foreign-placement`.

## Implement document components and scopes

Implement `DocumentComponent` or `DocumentScope` when a reusable component needs document assembly. Both receive a `DocumentContext`, which adds document-level operations to the [`state` and `report` of `ViewContext`](components.md#scope-hosts-names-and-state):

| Operation | Behavior |
| --- | --- |
| `contributeHead(content)` | Appends elements to `<head>` in registration order; use `StateKey` state to deduplicate |
| `atDocumentEnd(owner, callback)` | Registers an end-of-body section; the first registration per owner wins |
| `contributeScript(script)` | Registers a [`PageScript`](#contribute-a-page-script); each script ID emits once per page |
| `contributeWorker(module)` | Publishes a [`ScriptModule`](#dedicated-module-workers) as a dedicated worker; each name is declared once per page |
| `address()` | Returns the page's [`PageAddress`](sites.md#know-the-current-page-in-a-shared-layout) in a compiled site, or empty for a standalone page |
| `canonicalUrl()` | Returns the explicit canonical URL, otherwise the absolute published URL when there is one |
| `headings()` | Returns a snapshot of collected outline headings (complete inside `Documents.late`) |

A `DocumentScope` returns a single `DocumentElement` host and follows the same naming and identity rules as portable [`Scope`](components.md#scope-hosts-names-and-state).

## Outline headings and build a table of contents

`Heading` (portable) renders native `h1` through `h6` elements. A heading joins the document outline only when you call `outline(target)` and bind `target` on the page. The table of contents and site search index read the plain label while preserving rich inline markup in the HTML:

```java
var install = ElementRef.page("install");
Heading.of(2, "Install", Elements.code().text("mvn"), Elements.text(" verify"))
    .id(install)
    .outline(install);
```

- `Heading.of(level, text)` uses `text` for both visible markup and outline label. Levels outside `1` through `6` throw `IllegalArgumentException`.
- `.permalink()` ends the heading with a link to its own anchor, named "Link to <label>" and shown while the heading is hovered or the link has keyboard focus. A permalink on a heading without `id(...)` reports `heading-permalink`. Copying the URL to the clipboard is left to a page script.
- `Section.of(id, title)` binds a page-level ID on `<section>` and outlines that ID automatically for heading levels `2` through `4`. Use `Heading` directly for levels `1`, `5`, `6`, or rich heading phrasing.
- Ordinary HTML headings, dialog titles, and the footnotes heading are not outlined. If two headings outline the same target, the first is kept.

`TableOfContents.of(title)` uses a late callback to render the page's collected outline in the order it was collected, so you can place it before the sections. Heading levels 3 through 6 indent progressively. Call `.levels(min, max)` (within `1` through `6`) to filter entries to a heading level range, use `TableOfContents.headings(list)` for a fixed list, or use `DocLayout.of(sections...)` to pair sections with a sticky table of contents.

The title also names the navigation landmark by default. To keep the same visible title on two responsive outlines, give each landmark a distinct name with `TableOfContents.of("On this page").label("On this page, sidebar")` and `TableOfContents.of("On this page").label("On this page, compact")`. Keep the visible words in the accessible name.

For a compact outline, use `TableOfContents.of("On this page").initiallyCollapsed()`. The built-in disclosure starts closed and opens with a click or the keyboard. Omit the call to start open. Use [`scopeStyles`](components.md#customize-a-scoped-component) to adjust the navigation and its links, including when the compiler collects the headings later.

### Style a compact outline or a sidebar

Use `TableOfContents` parts to style both fixed and automatically collected entries. The disclosure contains the summary row and the list. `CHEVRON` applies in either state and `OPEN_CHEVRON` overrides it while the disclosure is open.

```java
var compact = TableOfContents.of("On this page")
    .initiallyCollapsed()
    .scopeStyles(s -> s
        .part(TableOfContents.DISCLOSURE, box -> box.border(Border.none()))
        .part(TableOfContents.SUMMARY, label -> label.fontSize(CssLength.px(15)))
        .part(TableOfContents.CHEVRON, icon -> icon.opacity(0.5))
        .part(TableOfContents.OPEN_CHEVRON, icon -> icon.opacity(1)));
```

For a sidebar, pass the configured outline to `DocLayout`. Use `LIST` for the list, `LINK` for every link, `linkAtLevel(1)` through `linkAtLevel(6)` for one heading level, and `CURRENT` for the link the browser marks with `:target-current`. The current link has a more specific selector than `LINK`. Use `CURRENT` to override its built-in font weight.

```java
var rail = TableOfContents.of("In this guide")
    .levels(2, 3)
    .scopeStyles(s -> s
        .part(TableOfContents.linkAtLevel(3), link -> link.ps(CssLength.px(19)))
        .part(TableOfContents.CURRENT, link -> link.underline()));
var layout = DocLayout.of(Section.of("install", "Install")).tableOfContents(rail);
```

Declare reusable outline styles as `ComponentStyle.Block<TableOfContents>`. `root`, `select` and `on` calls work there too.

Run `tessera examples check outline` for the [compact version](../examples/static/example/Outline.java) and `tessera examples check rail` for the [sidebar](../examples/static/example/Rail.java).

## Place footnotes

A `Footnote` defines one note. Use `reference()` to place an inline reference as `DocumentContent`. The first reference on a page assigns the note number. Every reference gets its own marker and backlink, while the note body expands once inside `Footnotes`.

```java
var engine = Footnote.of("latest Chromium and Firefox.").id("engine");
DocumentElement.of(Elements.p().text("Tessera targets current browsers"))
    .child(engine.reference());
Footnotes.of().title("Notes");
```

Both Java and Markdown produce a `section` with `role="doc-endnotes"`, named by its visible heading. References point to ordinary list items in an ordered list. For custom styles, target `[role=doc-endnotes] > ol > li`. Reserve `doc-footnote` for standalone notes outside that collection.

- **Previews**: Plain-text notes automatically generate a text preview. Notes with markup bodies have no preview unless you call `preview(String)` or `preview(IntoElement)`. Because an element preview is inserted at each reference, keep IDs out of reusable preview elements and prefer a string preview when referencing a note multiple times.
- **Placement and IDs**: `Footnotes.of()` may appear before or after references; if omitted, the list is appended automatically at the end of the document. Placing a second `Footnotes` list repeats entries and reports `duplicate-id`. Call `id(...)` before the first reference to name the endnote `fn-<id>` in the footnotes scope.

## Copy and wrap code

Use `CodeControls` from `dev.nthings.tessera.document.components` to add either button or both. The buttons share the filename and language header by default. Call `separateToolbar()` for a row above the listing. Style either placement with `CodeBlock.TOOLBAR`.

```java
var listing = CodeBlock.of(source).filename("Task.java").language("java");
var controls = CodeControls.of(listing).copyButton().wrapButton();
```

Copy sends `listing.source()` to the Clipboard API. It preserves spaces, tabs and final newlines, normalizes CRLF and CR to LF, and excludes tooltips and line numbers. Copy embeds one extra copy of the source in an escaped attribute. It requires a secure context such as HTTPS or localhost. The button reports success or failure beside it.

Wrap starts from the block's `wrapped()` setting. Each placement toggles independently. A page loads one module for its copy buttons and one for its wrap buttons. A standalone portable block and a decorator with no buttons add no script.

Run `tessera examples check listing` for the [annotated example](../examples/static/example/Listing.java).

## Preload a hero image

Wrap a portable [`Image`](sites.md#register-assets-and-images) with `HeroImage.of(image)` from `dev.nthings.tessera.document.components` to mark the primary above-the-fold image. It configures eager loading, `fetchpriority="high"`, and a `<head>` preload link. Placing more than one hero image on the same page reports `duplicate-hero-image`.

For [multiple resolutions](sites.md#offer-multiple-resolutions), the preload
copies `srcset` and `sizes` to `imagesrcset` and `imagesizes` and uses the same
fetch priority, CORS mode and referrer policy as the image. Configure these
on the image before wrapping it.

For a [picture with different compositions](sites.md#change-composition-with-the-viewport),
`HeroImage.of(picture)` contributes one preload per viewport range, including the range of
the fallback. The ranges are mutually exclusive. Each source preload uses its own
`imagesrcset` and optional `imagesizes`. Only the fallback preload carries the fallback
`href`. The whole picture occupies one hero slot.

## Add link preview tags

Place `SocialMeta` from `dev.nthings.tessera.document.components` in a page or a shared layout to add Open Graph and Twitter card tags to `<head>`:

```java
SocialMeta.of(title)
    .withDescription(description)
    .withImage("/og.png")
    .withSiteName("nthings.dev")
    .withArticle();
```

Place it once per page, for example with `Documents.fragment(preview, body)`. `SocialMeta` sets `og:title`, `og:type`, `og:url` (from `context.canonicalUrl()`), and, when given, the description, site name, and image, with matching `twitter:` tags. Relative images resolve against the published URL, falling back to the canonical URL. Without either, a relative image reports `social-meta-url`.

## Contribute a page script

A `PageScript` represents an ES module with a stable ID. Contribute application scripts through `DocumentContext`:

```java
DocumentComponent widget =
    context -> {
      context.contributeScript(PageScript.of("my-widget", moduleSource));
      return Elements.custom("my-widget");
    };
```

Each page emits a script ID once. Repeated registrations must have identical source, ordered imports, and timing, or compilation reports `page-script-conflict`. Built-in portable widgets such as `ContentTabs` and `SearchPalette` declare their bundled modules automatically during document compilation; see [Browser support](browser-support.md#component-scripts).

A page script runs after the page is parsed and does not delay painting. For a script that decides how the whole page looks, such as one that restores a saved preference, use `withBlockingRender()`:

```java
context.contributeScript(PageScript.of("text-size", moduleSource).withBlockingRender());
```

The page then waits for that script before its first paint. The script can run before the body is parsed, so wait for `DOMContentLoaded` to read elements. Keep it small, and use it rarely: a slow one leaves the page blank.

How scripts are packaged (embedded or external hashed files) is governed by the [output mode](sites.md#choose-an-output-mode).

### Import a vendored module

To use a third-party ES module, such as a small chart or date library, copy its ESM build into your project and declare it on the script with `withImports`. The script then imports it by name:

```java
var chart = ScriptModule.file("chart", Path.of("vendor/chart.mjs"));
var script =
    PageScript.of("sales-chart", "import { draw } from \"chart\"; draw(document.body);")
        .withImports(chart);
```

Under external output, Tessera publishes each imported module from your own origin at `<assetBase>/modules/<sanitized-name>-<hash>/<entry>`, and gives each page that runs an importing script a `<script type="importmap">` mapping the name to that file. Changing any file of a module gives all its files new URLs, so they can be cached forever. `ScriptModule.of(name, source)` and `ScriptModule.fromResource(name, anchor, resource)` build a module from a string or a classpath resource.

For a browser build with dynamic imports, workers or Wasm files, pass the build directory and its relative entry path. Tessera copies all regular files below that directory, skips symbolic links and preserves relative URLs. Use a dedicated output directory. Single-source modules use `index.js` as their entry.

```java
var charts = ScriptModule.directory("charts", Path.of("dist/charts"), "main.mjs");
var script = PageScript.of("charts", "import { draw } from 'charts'; draw();")
    .withImports(charts);
```

For generated files, use `ScriptModule.of("charts", "/main.mjs", files)` with a list of `Asset` values rooted at the module directory. Use browser-ready JavaScript. Resolve package dependencies during bundling or declare their bare names in the same import map.

- The name is a bare import specifier such as `chart` or `@scope/dates`; relative paths and URLs are rejected.
- A vendored module that imports another vendored module by name works when the page script declares both, since the import map covers every module on the page.
- Under inline output, the import map holds each module as `data:` URLs. Name every file the module loads with a literal, as in `import("./chunk.js")` or `new URL("./image.wasm", import.meta.url)`; a computed path reports `unembeddable-module`. A script loaded by URL must resolve its own dependencies without a page import map. Bundle it into one file or publish the complete directory externally.
- Two different sources under one name on one page report `script-module-conflict`. Pages of a site may use different sources under the same name.
- On a page with a [browser bundle](browser-rendering.md) under external output, the deployment `Content-Security-Policy` allows the inline import map, each `Documents.script(...)` and each authored `<style>` by its SHA-256 hash. It does not allow a script or style inside `Documents.rawHtml(...)`, which the compiler does not parse. A policy you set in `withHeaders` [replaces this one](sites.md#replace-the-policy-of-browser-bundle-pages).

The `unembeddable-module` diagnostic identifies the importing file, one-based line and column, the offending expression and the first path from the entry. The compiler scans reachable modules without evaluating branches. Inline publication recognizes `import.meta.url` as the base of a literal `new URL(...)` and cannot evaluate `import.meta.resolve(...)`. A missing file or a path outside the module requires correcting the browser build even if the external publisher can copy the directory.

### Dedicated module workers

Declare the entry that should run off the main thread. The name belongs to this page and can be reused with a different implementation on another route. A worker is created only when the application calls `startWorker`.

```java
var sum = ScriptModule.directory("sum", Path.of("dist/calculator"), "job.js");
DocumentComponent calculator = context -> {
  context.contributeWorker(sum);
  context.contributeScript(PageScript.of("total", """
      import { startWorker } from 'tessera:workers';
      const task = startWorker("sum");
      task.worker.onmessage = event => {
        document.querySelector("p").textContent = "Total " + event.data;
        task.terminate();
      };
      await task.ready;
      task.worker.postMessage([2, 3]);
      """));
  return Elements.main(p("Computing…"));
};
```

Install reply handlers immediately. Await `task.ready` before sending input, including when the entry uses top-level `await`. Startup sends a private port to the worker and completes only after the entry has evaluated. Catch startup errors on `ready`, handle later failures with `task.worker.onerror`, and use `task.terminate()` to close both the port and the worker. Cancelling startup rejects `ready` with `AbortError`.

An external build publishes a hashed tree under `<assetBase>/workers/` containing just the reachable files. An unused source file stays private. Use static imports and re-exports relative to each importer, and literal `new URL("./file.wasm", import.meta.url)` for assets. Bundle bare dependencies ahead of time. Cycles, absolute URLs, dynamic imports, escaped paths, queries and fragments report `invalid-worker-module`. The page import map is unavailable in the worker. The compiler scans these module references, leaving arbitrary network access and application protocols to the application.

Inline output stores the reachable graph in the document, once per path in each worker. A small `data:` module creates object URLs inside the worker, so the page can run from an offline file. A worker started this way has an opaque origin. Use packaged data or explicitly permitted URLs. It cannot assume the page's origin or cookies. The object URLs remain valid for later reads and are released when you terminate the worker. The page's security policy stays the same.

#### Start a module generated for several hosts

Some toolchains generate one loader for browsers, Node and Deno. It holds an `import("node:fs")` that no browser runs, but the compiler does not guess which branches are unreachable, so such an entry reports `invalid-worker-module`. Leave the generated files as they are and write a small entry next to them that does what the browser branch does.

For example, Kotlin 2.5.0 writes `calc.mjs`, `calc.import-object.mjs`, `calc.js-builtins.mjs` and `calc.wasm` for a module with an exported function `sum`. This `entry.mjs` replaces `calc.mjs`:

```js
import { importObject } from "./calc.import-object.mjs";

const { instance } = await WebAssembly.instantiateStreaming(
  fetch(new URL("./calc.wasm", import.meta.url)),
  importObject,
  { builtins: ["js-string"], importedStringConstants: "'" },
);
instance.exports._start();
self.onmessage = (event) => postMessage(String(instance.exports.sum(...event.data)));
```

```java
context.contributeWorker(
    ScriptModule.directory("calc", Path.of("build/worker"), "entry.mjs"));
```

Only the files that the entry reaches are published, so `calc.mjs` stays private. The same entry works in external and inline output. The names, the options and `_start` belong to the toolchain: read its loader again when you update it.

Run `tessera examples check workers` for the [complete Java example](../examples/static/example/Workers.java) with a two-file worker.
