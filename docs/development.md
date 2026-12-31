# Development

Use **JDK 25** and the repository’s Maven wrapper. Run `./mvnw -v` to check the JDK and Maven selected by your shell. On Windows use `mvnw.cmd`. The [Tessera CLI](cli.md) provides application commands, API search and offline examples.

## Repository layout

```text
tessera/
|-- pom.xml                   Parent POM and shared quality configuration
|-- tessera/                  Portable authoring library, components, and shared view engine
|-- tessera-compiler/         Document authoring, static site compiler, and preview server
|-- tessera-markdown/         Markdown pages converted to document content
|-- tessera-showcase/         Static showcase examples and Playwright E2E suite
|-- tessera-cli/              JVM command line with bundled discovery data (-Pcli)
|-- tessera-browser/          Opt-in GraalVM Web Image browser runtime (-Pwasm)
|-- tessera-browser-showcase/ Web Image builds and real-image browser acceptance (-Pwasm)
|-- examples/                 External Java consumers and compile-time checks
|-- config/                   Checkstyle and SpotBugs rule configurations
|-- docs/                     User guides and architecture
`-- .github/workflows/        GitHub Actions verification and release workflows
```

See [the CLI guide](cli.md) for packaging, offline discovery and inspecting trusted Maven projects. The default Maven reactor builds `tessera`, `tessera-compiler`, `tessera-markdown`, and `tessera-showcase`. Adding `-Pwasm` activates `tessera-browser` and `tessera-browser-showcase`; see [Browser rendering](browser-rendering.md#build-and-verify-the-showcase) for its separate toolchain prerequisites. Playwright is test-scoped in the showcases and never enters library dependencies.

## Build and verify commands

For a fresh clone, build the CLI and install the test browsers before the JVM gate. The Web Image gate has [additional prerequisites](browser-rendering.md#build-and-verify-the-showcase).

```sh
./mvnw -Pcli -pl tessera-cli -am package -DskipTests
export PATH="$PWD/tessera-cli/target/tessera/bin:$PATH"
tessera browsers install
./mvnw -Pcli clean verify
```

| Task | Command |
| --- | --- |
| Package jars without running tests | `./mvnw clean package -DskipTests` |
| Compile main and test sources | `./mvnw clean test-compile` |
| Find an example or inspect an exported member | `tessera api "mobile page outline"`, `tessera api Button.styles` |
| Check static public examples or the live counter | `tessera examples check static`, `tessera examples check counter` |
| Run JVM unit tests (no browsers) | `./mvnw test` |
| Install Playwright Chromium and Firefox | `tessera browsers install` |
| Install browsers and Linux OS packages | `tessera browsers install --with-deps` |
| Run unit tests, browser E2E, coverage, and quality gates | `./mvnw -Pcli clean verify` |
| Build static showcase site (`target/site`) | `tessera build` |
| Build consumer guide example (`target/guide`) | `tessera guide` |
| Build and serve static showcase at `http://localhost:8080/` | `tessera serve` |
| List site routes and resolve Maven dependencies | `tessera routes --resolve` |
| Print linked element tree for one showcase route | `tessera explain /overlays/` |
| Compare a tab’s active CSS at two widths | `tessera inspect /navigation/ --selector '[role=tab][aria-selected=true]' --property font-weight --width 390 --width 1440` |
| Trace authored styles and earlier values | `tessera styles /navigation/ --property font-weight --overrides` |
| Build Wasm showcase images and published site | `./mvnw -Pwasm -pl tessera-browser-showcase -am package -DskipTests` |
| Build and verify Wasm showcase in Chromium and Firefox | `./mvnw -Pwasm -pl tessera-browser-showcase -am verify` |
| Check source attribution across live updates in both browsers | `./mvnw -Pwasm -pl tessera-browser-showcase -am verify -Dtessera.sources=true -Dit.test=ImageSourceIT -Dfailsafe.failIfNoSpecifiedTests=false` |
| Check for forbidden `@SuppressWarnings` annotations | `./mvnw -Pcli,wasm validate` |
| Check Java formatting | `./mvnw -Pcli,wasm spotless:check` |
| Format Java source files in place | `./mvnw -Pcli,wasm spotless:apply` |
| Print local tool versions | `./mvnw -v`, `tessera doctor` |
| Remove Maven build outputs | `./mvnw -Pcli,wasm clean` |

Maven runs these checks during verification. Checkstyle also runs at `validate` on the main and test sources of every selected module, including module descriptors.

1. Surefire runs unit tests on the classpath during `test`.
2. Failsafe runs Playwright browser integration tests (`*IT`) during `integration-test` and checks outcomes at `verify`.
3. JaCoCo records coverage reports, and Spotless, Checkstyle, and SpotBugs enforce formatting and static analysis.

Install Playwright browsers once per machine and whenever the Playwright version in [pom.xml](../pom.xml) changes.

## Quality checks

The parent [pom.xml](../pom.xml) enforces uniform checks across modules:

| Gate | Requirement |
| --- | --- |
| `javac` lint and doclint (`-Werror`) | Zero compiler or Javadoc warnings (missing Javadoc is allowed) |
| Error Prone and NullAway | Strict JSpecify nullability contracts (`OnlyNullMarked=true`, `JSpecifyMode=true`) |
| `@CheckReturnValue` | Rejects discarded derived values on immutable value types |
| Checkstyle | Enforces style rules, including `///` Markdown documentation comments |
| SpotBugs | Bytecode analysis at maximum effort and low threshold |
| Spotless | Google Java Format, sorted imports, and clean whitespace |
| Warning-suppression check | Checkstyle forbids `@SuppressWarnings` on Java declarations. Comments and literals can discuss diagnostics. |

Read existing tests before changing test fixtures or adding coverage. Focus tests on observable output and browser behavior rather than private internal structures.

A test earns its place when a plausible bug would make it fail:

- Drive the public API with input an author, reader or host could produce, including broken files and odd text.
- Assert the published HTML, CSS, headers, diagnostics or browser behavior. Do not add production members that only tests use.
- Leave package structure, dependencies and build settings to the compiler, Checkstyle and review.
- Extend an existing scenario before adding a second one that fails for the same reason.
- Compare rules with many combinations, such as table headers, against a simple reference model over random input with a fixed seed.

## Browser verification

### Static showcase (`tessera-showcase`)

`PublishedSite` compiles the showcase once per JVM through `Compiler`, writes it via `SiteWriter`, and serves the directory over HTTP. Focused edge-case fixtures (such as right-to-left layouts or multiple search palettes) are served under `/fixtures/<name>/`.

Each `@BrowserTest` runs in both Chromium and Firefox unless pinned to one engine for an engine-specific feature (such as `::scroll-button()`). Each test receives a fresh `Session` (1440x900 viewport) whose `open(path)` helper checks that custom elements are defined. The test fails automatically on any uncaught page error, `console.error`, failed request, or same-origin HTTP error.

| Test class | Covered visitor behavior |
| --- | --- |
| `SiteSmokeIT` | Every route loads cleanly without overflow at 390px, 1440px, and 320px with WCAG text spacing |
| `AccessibilityIT` | axe-core WCAG A/AA audits in light mode, dark mode, open overlays, and forced colors |
| `NavigationIT` | Navigation, table of contents, pager, sticky header, footnotes, fragments, and view transitions |
| `ColorSchemeIT` | Color scheme toggle cycling, persistence across pages, unusable saved choices, and resolved `light-dark()` colors |
| `SearchIT` | Query filtering, keyboard navigation, `Ctrl+K` and `/` shortcuts, and independent search palettes |
| `OverlaysIT` | Modals, drawers, popovers, Pages menu, inspector, and tooltips |
| `DisclosureIT` | Tabs, accordions, and carousels with native or external controls, including RTL writing direction |
| `FormsIT` | Validation, switches, selects, growing textareas, and choice cards |
| `DataIT` | Scrolling and stacked card tables, code blocks, and `content-visibility` lists |
| `LayoutIT` | Grids, cards, prose, density scaling, and container queries |
| `MotionIT` | Reduced motion, scroll progress, viewport reveal animations, and spring transitions |
| `WidgetIT` | Keyboard path through tabs, dialogs, and search in default, refined, and unstyled form |
| `PlotIT` | Chart gaps, linked panel alignment, and timeline labels on narrow screens |
| `WorkerIT` | Published and inline module workers, including an offline page |
| `BrowserStyleReportIT` | Cascade ranking and token tracing in the browser style report |

Inspect static test failures here:

- Failsafe reports: `tessera-showcase/target/failsafe-reports/`
- Failure traces and screenshots: `tessera-showcase/target/playwright/{chromium,firefox}/<class>/`
- CI artifact: `playwright-diagnostics`

### Wasm showcase (`tessera-browser-showcase`)

Under `-Pwasm`, the suite publishes the built Wasm images through `PublishedWeb` and serves them with full deployment response headers (`Content-Security-Policy` and `Speculation-Rules`). Each engine launches once per JVM with a fresh browser context per test, failing on any undeclared page error, `console.error`, or CSP violation.

Shared browser scenarios run in Chromium and Firefox. The Chromium-only cases exercise IME composition, event handling and root lifetime. Use Playwright’s clock to advance timers. Drive the showcase through visible controls and assert the behavior a visitor can observe. Keep fault injection in the test, for example by interrupting a real download through Playwright. Failsafe reports live under `tessera-browser-showcase/target/failsafe-reports/` and, when CI fails, in the `wasm-diagnostics` artifact.

CI runs `./mvnw -Pwasm -pl tessera-browser-showcase -am verify` in its own job, on the Oracle GraalVM release that `webimage.version` in [tessera-browser/pom.xml](../tessera-browser/pom.xml) names.

## Change policy

- Use records for closed values with a stable set of components. Keep extensible configuration and compilation results in final classes with named factories or compiler-controlled construction. Return immutable snapshots of collections and preserve value equality where callers deduplicate contributions.
- Name methods that return a changed copy of an immutable configuration object `with*` or `without*`, and read accessors after the property. CSS values, such as `Transition`, and styling choices keep their CSS vocabulary. Fluent methods without the prefix change the builder they are called on.
- Update implementation, examples, tests, and documentation in the same change whenever public behavior changes.
- Replace superseded APIs directly; do not leave compatibility shims, deprecated aliases, or parallel legacy paths.
- Use Conventional Commits for commit messages.

## Maintain documentation

Write documentation in plain language following [ISO 24495-1:2023](https://www.iso.org/standard/78907.html) (Relevant, Findable, Understandable, Usable):

- Give every file a clear audience and purpose, with task-oriented headings.
- Keep one focused subject per paragraph; use active voice, plain words, and concise sentences.
- Maintain a single source of truth per contract; cross-link instead of duplicating explanations.
- Balance prose with tables for exact mappings, numbered steps for ordered procedures, bullets for parallel items, and Mermaid diagrams chosen for the concept being explained.
- Keep all guides forward-looking and current; keep change history in Git, not in docs.
- Never use em-dashes or en-dashes as prose punctuation. Format Markdown files with Prettier.
- Verify all links, code examples, commands, and Mermaid syntax before committing.

Choose Mermaid diagram types to match the relationship you are illustrating:

| Question                                        | Diagram type      |
| ----------------------------------------------- | ----------------- |
| How do types, interfaces, or modules relate?    | `classDiagram`    |
| How do entities and generated artifacts map?    | `erDiagram`       |
| How do participants interact step by step?      | `sequenceDiagram` |
| What states and transitions can an owner enter? | `stateDiagram-v2` |
| How do data stages or precedence layers flow?   | `flowchart`       |
