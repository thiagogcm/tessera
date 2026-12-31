# Compiler internals

The static compiler in `tessera-compiler` separates page preparation from HTML emission so multi-page sites can validate every route, resolve cross-page links, and merge styles in a fixed order before writing output. It shares expansion, linking, validation, and CSS collection with the [browser runtime](browser-internals.md).

See [Architecture](architecture.md) for package boundaries and [Sites](sites.md) for public compilation inputs and outputs.

## Prepare a page

`PageCompiler` orchestrates document expansion, reference linking, and validation (including the `wasm-mount-placement` check):

```mermaid
sequenceDiagram
    accTitle: Static page preparation pipeline
    accDescr: PageCompiler delegates layout to DocumentPass, which invokes shared ViewExpansion and ReferenceLinker, then runs ViewValidation before creating a PreparedPage.
    participant Page as PageCompiler
    participant Doc as DocumentPass
    participant Expand as ViewExpansion (its base class)
    participant Link as ReferenceLinker
    participant Validate as ViewValidation
    participant Prepared as PreparedPage

    Page->>Doc: Lay out body, deferred, late, and contributions
    Doc->>Expand: Expand portable and document nodes
    Expand-->>Doc: ViewNode tree and collected styles
    Doc->>Expand: Link ordered body and head trees
    Expand->>Link: Resolve ElementRefs, late slots, keys, and tooltips
    Link-->>Expand: LinkedNode tree
    Expand-->>Doc: Linked document
    Doc->>Expand: Resolve collected OutlineHeading refs
    Doc-->>Page: Linked trees, headings, scripts, and bundles
    Page->>Validate: Index IDs and run semantic and accessibility rules
    Validate-->>Page: Outgoing URLs, metadata, and diagnostics
    Page->>Page: Throw CompilationException if errors exist
    Page->>Prepared: Keep linked trees, styles, IDs, headings, and URLs
```

| Collaborator | Responsibility |
| --- | --- |
| `DocumentPass` | The `ViewExpansion` of a document. Orders deferred priorities, late callbacks, document-end sections and head contributions. Lowers the placements only documents have (raw HTML, scripts, deferred and late content, Wasm mounts). Collects outline headings, page scripts, bundled widget scripts and bundles |
| `ViewExpansion` | Expands components and scopes, enforces one element host per scope, allocates `ViewScope` identities, collects styles, and preserves origins |
| `ViewState` | Tracks `StateKey` values, reference bindings, DOM IDs, scope counters, transition keys, and expansion diagnostics |
| `ReferenceLinker` | Resolves `ElementRef` targets and late slots, validates sibling keys, lowers form defaults (`ControlLowerer`), preserves transparent groups, and places tooltip companions |
| `ViewValidation` / `AccessibilityRules` | Runs markup, security, image, command, URL, and ARIA checks |
| `MountRules` | Checks where Wasm mounts are placed and that a press-activated one has a start button |
| `PreparedPage` | Record of the linked trees, page `StyleSheet`, IDs, headings, URLs, transition keys, scripts, and Wasm mounts |

### Placement, linking, and defensive copying

`DocumentPass` expands content in the order that [Placement order and trust boundaries](documents.md#placement-order-and-trust-boundaries) describes. Document-end and head passes loop until fixed point so contributions can register further contributions.

`ReferenceLinker` transforms `ViewNode` trees into `LinkedNode` trees. Component boundaries, scope boundaries, fragments, and keyed children remain transparent `LinkedNode.Group` wrappers (flattened during HTML emission) so keyed content returned from late callbacks participates in its enclosing sibling namespace. Tooltip companions are spliced immediately after their invokers.

Linked tags own copies of their attribute maps and child lists. `TagElement.copy` copies one tag and shares its children and `ElementRef` identities. Built-in wrappers such as `Field` and `Image` copy elements when adding labels, hints, errors, or anchors so repeated compilations never mutate a caller's retained builder.

### Validation and prepared pages

Image, picture and [content frame](styling.md#place-every-child) checks run during expansion while authored CSS is available. Linked-tree validation then checks fragment targets, invoker commands, URLs (in both `<head>` and `<body>`), and body accessibility rules. Ambiguous ID bindings and unresolved references are flagged so dependent checks do not emit secondary errors.

`PreparedPage` retains its own `StyleSheet`, which `SiteCompiler` merges into the site stylesheet, and keeps only the first location for each outgoing URL and `TransitionKey`. Diagnostics gain the page's route and title when they are reported. Emission reads `PreparedPage` without ever calling application callbacks a second time.

## Coordinate a site

`SiteCompiler` runs one compilation per instance and gates it into four ordered stages. Application exceptions propagate directly; authoring errors halt at the end of the failing stage and throw `CompilationException`:

```mermaid
stateDiagram-v2
    accTitle: Site compilation stages
    accDescr: SiteCompiler checks route and file paths, prepares routes concurrently, runs cross-route validation, and emits pages and site artifacts. Authoring errors transition to Rejected. Editorial warnings allow publication.
    [*] --> CheckingPaths
    CheckingPaths: Validate routes, registered assets, and reserved paths
    CheckingPaths --> Rejected: Path diagnostics
    CheckingPaths --> Preparing: Paths are distinct
    Preparing: Prepare routes concurrently on virtual threads
    Preparing --> Rejected: Page errors (in route order)
    Preparing --> Validating: Every page prepared
    Validating: Merge CSS in route order, then validate links, fragments, transitions, and generated asset paths
    Validating --> Rejected: Site diagnostics
    Validating --> Emitting: Site is valid
    Emitting: Emit pages concurrently
    Emitting --> Compiled: Assemble CompiledSite, search index, and sitemap
    Rejected: Throw CompilationException
    Rejected --> [*]
    Compiled: Return CompiledSite
    Compiled --> [*]
```

- **Theme contrast**: `CompilationSettings`, the configuration that a `Compiler` holds, rejects a theme with contrast diagnostics, so neither `PageCompiler` nor `SiteCompiler` receives a failing theme. `Theme.contrastFailures()` measures the pairs that `internal.css.ContrastPairs` lists, which include the `Tints` recipes the components paint with. Expansion runs the same check on a theme that an element or scope sets. See [Theme contrast](diagnostics.md#theme-contrast).
- **Concurrency and determinism**: Route preparation and page emission run on virtual threads (`Executors.newVirtualThreadPerTaskExecutor`), preserving route declaration order for diagnostics, CSS merging, search entries, sitemap entries, and returned `pages()`.
- **Cross-route validation**: `SiteValidator` resolves local URLs against each route's `documentUri()`, decodes percent-encoding, ignores queries, follows declared redirects, looks each path up in the path registry (which holds the `index.html` aliases), validates fragments against target page IDs, and verifies that every `TransitionKey` spans at least two routes.
- **Path registry**: `OutputPaths` claims every URL a compilation publishes or serves: route paths with their document URLs and output files, registered and generated files, endpoints and redirect sources. A second claim on a path, or a written file where another written file needs a directory, is reported as it is claimed. Declared paths are claimed before any page renders; the content-hashed resources pages link are claimed after preparation, and identical ones are published once.

## Emit resources

`HtmlWriter` handles context-sensitive OWASP encoding and the HTML envelope. It returns a `PageHtml`: the text, the `EmbeddedResource`s inside it, and its deployment headers. The writer records every inline script and style it writes, so the policy of a page with a bundle allows exactly those by hash. `PageResources` hashes and encodes the final stylesheet once and each distinct `PageScript` once per compilation, and publishes the vendored `ScriptModule`s those scripts import under `<assetBase>/modules/` with a per-page import map. `BundlePublication` resolves each `WasmBundle` into content-hashed files under `<assetBase>/wasm/`, publishes the shared `wasm-bootstrap.js`, and builds the policy from the recorded texts.

Inline output publishes none of these files. `EmbeddedModule` turns each file of a vendored module into a `data:` URL. Such a URL cannot be the base of a relative path, so `EmbeddedModule` gives each file a name in the import map and rewrites the references that `ModuleReferences` finds by reading the module's tokens. `HtmlWriter` writes each launcher and image at the end of `<body>` as gzip in base64, in a `<script type="application/gzip">` element that the browser does not run. The bootstrap finds the element by the file's URL, decompresses it into a `blob:` URL, and then loads it as it would load the published file, with the same integrity check.

`CompiledPage` and `CompiledSite` keep the `PublishedBundle` of each mounted application and the embedded resources, so `sizes()` can report a publication after the fact. No pass measures anything.

`SiteArtifacts` generates `search-index.json` (from routes, keywords, outlined headings and linked body text), optional `sitemap.xml` (when `baseUrl` is configured), and `_headers` (site headers, immutable caching for the content-hashed files the compilation generated, and per-route deployment headers).

## Preserve diagnostic and source provenance

`Location` captures optional route, page title, component path, element tag, DOM ID, and `SourceLocation`. Contribution records pair head, document-end, and heading registrations with their originating locations across deferred and late boundaries.

During linked-tree validation the compiler matches a [content origin](diagnostics.md#warn-on-imported-content) by identity and a permitted editorial rule by code. Page diagnostics retain severity when the compiler adds route and title. Each prepared page carries its own warnings so parallel preparation preserves route order even when other pages fail.

`SourceProvenance` reads caller locations via `internal.diagnostic.SourceCapture`. On the JVM, `SourceTracking` implements capture with `StackWalker`, skipping JDK frames and Tessera's own frames, which it recognizes by package prefix and by the archive the class came from. It stops at the first compiler frame, since library components expand below it without a caller of their own. See [Diagnostics](diagnostics.md#trace-elements-to-java-source) for public usage.
