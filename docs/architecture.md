# Architecture

Tessera runs one shared expansion, reference-linking, semantic validation, and CSS collection engine across two backends: static HTML site compilation and experimental live WebAssembly browser roots. Applications compose mutable builders; each expansion captures an immutable linked tree before emitting HTML or reconciling the DOM.

This guide helps maintainers navigate module boundaries, placement types, identity scoping, and CSS assembly. See [Compiler internals](compiler.md) for static pass orchestration and [Browser runtime internals](browser-internals.md) for DOM reconciliation and lifecycle ownership.

## Rendering paths

Static compilation prepares complete HTML pages, shared stylesheets, and static assets. Browser rendering produces a linked `ViewSnapshot` for a single mounted root and reconciles it against the live DOM. Compile-time placement types guarantee that document-only content never reaches a browser root and live content never reaches the static compiler.

```mermaid
flowchart LR
    accTitle: Shared expansion with two output backends
    accDescr: Portable components feed shared expansion, linking, validation, and CSS collection. Static document assembly lowers to prepared pages and static files; live views lower to snapshots and DOM reconciliation.
    Portable["Portable elements and components"] --> Shared["Shared expansion, linking, and CSS collection"]
    Document["Document assembly (tessera-compiler)"] --> Shared
    Live["Live bindings and effects (tessera-browser)"] --> Shared
    Shared --> Validate["Shared semantic validation"]
    Validate --> Page["Document checks and PreparedPage"]
    Page --> HTML["HTML, CSS, JS, and site artifacts"]
    Validate --> Snapshot["ViewSnapshot"]
    Snapshot --> DOM["DOM reconciliation"]
```

## Module and package boundaries

The reactor defines four library artifacts, each a JPMS module, plus two showcase projects and the `tessera` command-line tool. The [examples](../examples/README.md) are source files that the command-line tool packages and checks. The release workflow publishes `tessera`, `tessera-compiler`, and `tessera-markdown` to Maven Central. The experimental `tessera-browser` backend builds from source. Both backends require `dev.nthings.tessera` transitively.

| Module and artifact | Package | Visibility and responsibility |
| --- | --- | --- |
| `dev.nthings.tessera` (`tessera`) | `foundation` | Public fluent composition traits and `@KotlinReceiver` marker |
| `dev.nthings.tessera` | `diagnostic` | Public `Diagnostic`, `Location`, and `SourceLocation`, shared by every package that reports authoring problems |
| `dev.nthings.tessera` | `css` | Public typed CSS values, tokens, declarations, `ScopeStyle`, `TransitionKey`, and `Theme`, which reports its own contrast failures; serialization stays package-private |
| `dev.nthings.tessera` | `visualization` | Public data and geometry for plots: series, intervals, scales, selections and the SVG they draw; needs no browser |
| `dev.nthings.tessera` | `core` | Public portable elements, `Component`, `Scope`, `ViewContext`, `ElementRef`, `OutlineHeading`, and the `DocumentContent` type that portable content extends |
| `dev.nthings.tessera` | `components` | Public portable widgets |
| `dev.nthings.tessera` | `internal.authoring`, `internal.diagnostic`, `internal.foundation` | Closed builder data, source capture, and the `DiagnosticSink` every check reports to, shared by the compiler and browser, and the `BasePath` that each backend adds to the URLs it emits. Only the compiler also uses the internal hashing and identifier helpers. Markdown imports content through the public `Elements.at` API |
| `dev.nthings.tessera` | `internal.css`, `internal.components`, `internal.engine` | Shared `StyleSheet`, the `Tints` that components paint with and the `ContrastPairs` measured for them, structured SVG icons, the `LongForm` text styles of `Prose` and `DocLayout`, widget bridges, `Placement`, `ViewExpansion`, `ReferenceLinker`, `LinkedNode`, `ViewValidation`, and the `UrlAttributes` and `CssUrls` that find the URLs of a page; qualified-exported to `dev.nthings.tessera.compiler` and `dev.nthings.tessera.browser` |
| `dev.nthings.tessera` | `internal.live` | Live rendering entry point (`ViewRenderer`, `EffectPlacement`, `ViewSnapshot`, `ViewException`); qualified-exported only to `dev.nthings.tessera.browser` |
| `dev.nthings.tessera.compiler` (`tessera-compiler`) | `asset` | Public `Asset`, `OutputPath`, and `OutputMode`: published files, their paths, and whether a page links or holds them |
| `dev.nthings.tessera.compiler` | `image` | Public `ImageVariants`: resolution variants of a local image and the component that shows them; the only package that uses `java.desktop` |
| `dev.nthings.tessera.compiler` | `document`, `document.components` | Public document placement (`DocumentElement`, `Documents`, `DocumentComponent`, `DocumentScope`), `WasmBundle`, and document-only components |
| `dev.nthings.tessera.compiler` | `page` | Public `PageDocument` and `SeoMetadata`, the definition of one page, its results `CompiledPage` and `CompilationException`, and what a result published: `PublicationSizes`, `PublishedBundle`, and `EmbeddedResource` |
| `dev.nthings.tessera.compiler` | `site` | Public `SiteDefinition`, `SiteRoute`, route-derived `SiteNavigation`, `FontFace`, `LinkSpeculation`, and the result `CompiledSite` |
| `dev.nthings.tessera.compiler` | `compiler` | Public `Compiler`, the entry point that compiles pages and sites, `Inspector`, which explains what a compiler does with a page, and `SiteProject`, which pairs a site with its compiler for tools |
| `dev.nthings.tessera.compiler` | `publish` | Public `SiteWriter` and `SitePreviewServer`: a compiled site on disk or over HTTP |
| `dev.nthings.tessera.compiler` | `inspect` | Public `PageTree`, `SourceTracking`, `BrowserSource`, and `BrowserStyleReport`: where elements and styles come from, on the JVM and in the browser |
| `dev.nthings.tessera.compiler` | `webimage` | Public `WebImageBuild`, which builds GraalVM Web Images, `SourceOverlay`, which makes their classes report the Java source of each element, and `GraalWebImage`, which reads them as a `WasmBundle` |
| `dev.nthings.tessera.compiler` | `internal.page` | Unexported page preparation and HTML emission (`CompilationSettings`, `PageCompiler`, `DocumentPass`, `HtmlWriter`) and the bundled widget scripts |
| `dev.nthings.tessera.compiler` | `internal.resource` | Unexported files and inline code a page loads and the registry of published paths (`PageResources`, `BundlePublication`, `OutputPaths`) |
| `dev.nthings.tessera.compiler` | `internal.site` | Unexported site coordination, validation, and generated files (`SiteCompiler`, `SiteValidator`, `SiteArtifacts`) |
| `dev.nthings.tessera.compiler` | `internal.document` | Unexported `DocumentTree`, its document-only placements, the attributes of a Wasm mount host, and cross-package builder access |
| `dev.nthings.tessera.markdown` (`tessera-markdown`) | `markdown` | Public `Markdown` parser and `MarkdownPage`; converts commonmark-java syntax trees to document content |
| `dev.nthings.tessera.browser` (`tessera-browser`) | `browser` | Public live authoring (`LiveContent`, `LiveElement`, `Live`, `BrowserEntry`, `BrowserRoot`, `BrowserServices`, `BrowserElement`, live adapters), a thin layer over the runtime packages |
| `dev.nthings.tessera.browser` | `browser.event` | Public `Events` keys, `EventOption`, and the event interfaces that handlers receive; needs no DOM |
| `dev.nthings.tessera.browser` | `browser.visualization` | Public browser input for plots (`TimeCursor`, `TimeBrush`, `TimeControls`, `SeriesOverview`, `LiveSeries`, `LinkedMarks`, `FacetMenu`), built only on the public API of `browser` |
| `dev.nthings.tessera.browser` | `internal.mount` | Unexported runtime of a root: `MountedRoot` renders and commits, `Lifetime` owns browser work, `DomReconciler` and `FormControl` patch the DOM, and `WidgetController` is the contract of a stateful widget and of the controls a root runs without an adapter |
| `dev.nthings.tessera.browser` | `internal.widget` | Unexported controllers of the built-in dialogs, tabs, and search palette |
| `dev.nthings.tessera.browser` | `internal.dom` | Unexported JavaScript bridge (`Dom`, `WidgetDom`, `NativeEvent`), the only code that touches the DOM |
| `dev.nthings.tessera.browser` | `internal.graal` | Unexported substitutions that make JDK threads, locks, and checksums work in a Web Image |
| `tessera-cli` | `cli` | The commands, the reference generated from them, and `Packager`, which writes the packaged files at build time |
| `tessera-cli` | `cli.catalog` | Offline answers from the packaged files: the index of the public API, the diagnostic rules, and the bundled examples |
| `tessera-cli` | `cli.process` | Child processes: `ProjectRun` builds a trusted project and asks its worker one `Request` |
| `tessera-cli` | `cli.worker` | The process that loads the project or a saved publication and answers one `Request`, on the project's own classpath |
| `tessera-cli` | `cli.browser` | Inspections and journeys of a compiled site in a real browser |
| `tessera-cli` | `cli.publication` | Saved publications, with the project inputs and Java sources they came from |
| `tessera-cli` | `cli.protocol` | `Request`, `Reply` and `Project`, the `Exchange` that carries them between both processes, the `JourneyLanguage` of a plan, and the packaged files |
| `tessera-showcase`, `tessera-browser-showcase` | Showcase projects | Public-API examples and HTTP-served Playwright integration suites |

Inside `tessera`, the engine knows `core` and `css` but no built-in component, so a widget needs no case in the engine. What a component only declares, such as its `Tints` or its `BundledBehavior`, sits below `components`, where the engine and the backends can read it:

```mermaid
flowchart TD
    accTitle: Package dependencies inside tessera
    accDescr: Visualization uses components. Components use core, internal.components and internal.css. Internal.live uses internal.engine. The engine uses core, internal.authoring and internal.css. Core uses css. Css uses diagnostic and foundation.
    visualization --> components
    components --> core
    components --> icss["internal.css"]
    live["internal.live"] --> engine["internal.engine"]
    engine --> core
    engine --> icss
    core --> css
    icss --> css
    css --> base["diagnostic, foundation"]
```

Inside `tessera-compiler`, every dependency points down. Definitions and results never know what compiles, writes, or inspects them:

```mermaid
flowchart TD
    accTitle: Package dependencies inside tessera-compiler
    accDescr: The compiler package uses inspect and internal.site. The internal.site package uses internal.page, which uses internal.resource. Internal.site and publish use site, which uses page, as internal.resource does. Page uses document and asset. Of this module, the webimage, inspect and image packages use only document and asset.
    compiler --> inspect
    compiler --> isite["internal.site"]
    isite --> ipage["internal.page"]
    ipage --> iresource["internal.resource"]
    isite --> site
    publish --> site
    iresource --> page
    site --> page
    page --> document["document, asset"]
    webimage --> document
    inspect --> document
    image --> document
```

Inside `tessera-browser`, the public package adapts the runtime and the runtime never calls back into it. An application callback reaches the runtime as a function or as `LiveBehavior` data:

```mermaid
flowchart TD
    accTitle: Package dependencies inside tessera-browser
    accDescr: The browser.visualization package uses browser. Browser uses internal.widget and internal.mount. Internal.widget uses internal.mount, which uses internal.dom. Internal.dom uses browser.event.
    plots["browser.visualization"] --> browser
    browser --> widget["internal.widget"]
    browser --> mount["internal.mount"]
    widget --> mount
    mount --> dom["internal.dom"]
    dom --> event["browser.event"]
```

On the module path, portable component libraries require only `dev.nthings.tessera` (which has no `jdk.httpserver` or Web Image dependency), static applications require `dev.nthings.tessera.compiler`, and browser applications require `dev.nthings.tessera.browser`. Classpath execution (including GraalVM Web Image builds) does not enforce JPMS qualified exports.

## Content families and contexts

Three placement families separate capabilities at compile time:

```mermaid
classDiagram
    accTitle: Expansion contexts and placement families
    accDescr: DocumentContext and LiveContext extend ViewContext. Portable, document, and live components each produce their own content family; only document and live builders accept portable children.
    direction LR
    class ViewContext
    class DocumentContext
    class LiveContext
    ViewContext <|-- DocumentContext
    ViewContext <|-- LiveContext

    class Component
    class Scope
    class IntoElement
    class TagElement

    class DocumentComponent
    class DocumentScope
    class DocumentContent
    class DocumentElement

    class LiveComponent
    class LiveScope
    class LiveContent
    class LiveElement

    Component ..> ViewContext : receives
    Component ..> IntoElement : produces
    Scope ..> ViewContext : receives
    Scope ..> TagElement : host

    DocumentComponent ..> DocumentContext : receives
    DocumentComponent ..> DocumentContent : produces
    DocumentScope ..> DocumentContext : receives
    DocumentScope ..> DocumentElement : host
    DocumentElement ..> IntoElement : wraps
    DocumentContent <|-- IntoElement
    DocumentContent <|-- DocumentComponent
    DocumentContent <|-- DocumentScope

    LiveComponent ..> LiveContext : receives
    LiveComponent ..> LiveContent : produces
    LiveScope ..> LiveContext : receives
    LiveScope ..> LiveElement : host
    LiveElement ..> IntoElement : wraps or accepts
```

- **Closed portable tree**: `Element` is sealed. Concrete builders (`TagElement`, `FragmentElement`) write into package-internal storage. Each package that keeps such data (`core`, `css`, `components`, `document`) opens it to the library through one accessor, implemented beside the data and registered at class load: `AuthoringAccess`, `CssAccess`, `WidgetBridge`, and `DocumentAccess`. These four pairs are the only packages that depend on each other in both directions. Public builders stay free of inspection escape hatches.
- **Parameterized backend payloads**: Document lowering (`DocumentPass`) and live lowering (`ViewRenderer`) both extend `ViewExpansion<C, M>`, which expands every `Placement<C, M>`. `C` is the context the callbacks of the family receive, and `M` is backend-owned data. Each backend lowers only the placements that extend `Placement.Extension`. Document leaves carry trusted HTML or a script, and Wasm mount hosts their activation (`DocumentPayload`); live hosts carry event/control/widget bindings and live leaves carry effects.
- **Composition across families**: `Live.compose` and `Documents.compose` place content of their family in a portable layout. The layout holds only an opaque `PortableNode.Place`, and `internal.authoring.Composition` keeps the content each place stands for. `ViewExpansion` resolves a place while it expands that composition, so portable components never see a backend type.
- **Explicit scope hosts**: Every scope family returns its single authored host (`TagElement`, `DocumentElement`, or `LiveElement`). `ScopeDefinition` shares `scopeName()`, `scopeId()`, and `configureScope(ScopeStyle)`. Expansion stamps `data-scope` and `data-scope-id` directly onto the returned host without inserting wrapper elements or overwriting inner scopes.
- **Context isolation and lifetime**: Every callback receives a context backed by `internal.engine.ExpansionContext`. Portable components always receive `ViewContext` even when expanded inside a document or live root, preventing cross-family leakage. `internal.engine.ViewState` owns `StateKey` state, bound identities, and diagnostics for one expansion (one compiled page or one attempted live render); rejected browser renders discard it. `internal.page.DocumentPass`, the document expansion, also holds static outline headings and head, document-end, and script contributions.

## Built-in components and widgets

Portable built-in widgets extend package-private `BuiltinComponent` (no new identity scope; records class name in diagnostics) or `BuiltinScope<B>` (adapts a private `Scope` for stable scope naming, CSS scoping, and instance ID). `Modal` and `Drawer` share `DialogView`; `DocumentElement.of(...)` and `LiveElement.of(...)` each call `TagHost.toTagElement()` once. Implementations return a fresh tag. For a stored tag, use `tag.copy()` to isolate host edits while preserving child objects and reference handles.

Widgets that number, collect, or preload across a page (`Footnote`, `Footnotes`, `TableOfContents`, `DocLayout`, `HeroImage`, `DocumentSection`) live in `tessera-compiler`'s `document.components`. Portable widgets never import `document` or `browser`. Interactive portable widgets (`ContentTabs`, `SearchPalette`, `Dropdown` command menus, `ColorSchemeToggle`, `CopyButton`) declare an `internal.authoring.BundledBehavior`: static lowering attaches its bundled ES module. In a browser root, `internal.mount.LiveBehavior` finds copy buttons, color scheme pickers and tooltips by their markup and attaches a controller. Widgets whose state an application can own have `tessera-browser` adapters instead, which read the widget's parts through `internal.components.WidgetBridge` and attach the Java controllers of `internal.widget` to the same markup.

A `Heading` attaches `OutlineHeading` metadata to its element. `DocumentPass` collects it and resolves each target's fragment ID after linking, for both `TableOfContents` and `search-index.json`.

## Identity scoping

`ElementRef` represents symbolic element identity until linking. The first named reference bound to an element selects its DOM ID, anonymous references alias it, and conflicting named references become diagnostics.

`internal.engine.ViewScope` qualifies scoped IDs, and `ViewState` numbers generated ones per scope. Keyed children extend the scope using the nearest named owner element (if any) and the hexadecimal UTF-16 encoding of the key, avoiding separator collisions. `ViewScope` also tracks whether any enclosing scope prefix was encounter-order-generated, allowing expansion to reject unstable keyed content with `generated-scope-id`.

## Stylesheet assembly

`Styled` composes package-private property traits over `Declarations`, which enforces shorthand/longhand replacement and retains conditional rules and referenced `Keyframes`. The `css` package keeps serialization package-private and exposes rule collection to `internal.css.StyleSheet` via `CssAccess`. `CssProperty` names the shorthand of each longhand, which gives both the emission order and what a shorthand replaces. `Declarations` and `ScopeStyle` describe their rules once, as a walk over a package-private `CssSink`: one sink serializes the walk to text and another folds it into a 64-bit FNV-1a hash, so equal hashes mean equal text by construction, and a nested rule that writes nothing reaches neither. Element and scope rules are named by those structural hashes, and a stylesheet serializes a rule only the first time it registers that name. States, group states, media features, container queries, and starting styles are all a `Condition`, nested in the one rule of the style they are written on in a fixed order; a condition an enclosing rule already requires is not nested again. A live root builds each turn's stylesheet from the previous one, so a rule that persists across turns is serialized once for the life of the root, and the styles a component shares between its placements are configured once.

Both static documents and mounted browser roots emit from the same `StyleSheet` rules in this cascade order:

```css
@layer reset, base, theme, components, utilities;
```

| Source | Generated representation |
| --- | --- |
| Element styles | One `u-*` class per element in `utilities`, with conditional rules nested in it |
| `ScopeStyle` rules | Deduplicated `@scope ([data-scope="..."])` blocks in `components` |
| Referenced `Keyframes` | Emitted once in `base` |
| `Theme` overrides | CSS custom properties in `theme`, written by the same walk as a theme set on an element |
| `live(...)` declarations | Static declarations in HTML; element-local `--tl-*` custom properties with `@property` in browser roots |

## Backend ownership boundaries

- **Static compiler (`tessera-compiler`)**: `PageCompiler` and `SiteCompiler` separate preparation (`PreparedPage`) from emission (`HtmlWriter`), keeping compilation pure and side-effect-free. `SiteWriter` and `SitePreviewServer` handle disk and HTTP publication. See [Compiler internals](compiler.md).
- **Browser runtime (`tessera-browser`)**: `BrowserRoot` is the public handle of a `MountedRoot`, which owns the view callback, committed tree, reference map, ID set, scheduling, and stylesheet (`StyleSink`). `BrowserServices` starts work that a `Lifetime` owns. `DomReconciler` manages native DOM patching, listeners, control properties, widget controllers, and effects; `Dom` encapsulates GraalVM Web Image interop. See [Browser runtime internals](browser-internals.md).
