# Tessera

Tessera compiles Java components into HTML, CSS, and static assets. It provides typed element and style builders, reusable UI components, and tools for compiling and publishing multi-page sites.

Use Tessera to build documentation, content sites, or server-rendered HTML in Java applications. The compiler checks element references, local links, form defaults, and accessibility rules before returning output. Built-in components rely on native browser controls and add small ES modules only for behavior that needs a script, such as filtering, tab selection, menu focus return, or tooltips.

Tessera requires **JDK 25** and targets current stable **Chromium and Firefox**. See [Browser support](docs/browser-support.md) for platform features and progressive fallbacks. An opt-in [browser rendering backend](docs/browser-rendering.md) mounts the same portable components in the browser through WebAssembly.

## Try the showcase

From the repository root with JDK 25, build and launch the [CLI](docs/cli.md).

```sh
./mvnw -Pcli -pl tessera-cli -am package -DskipTests
export PATH="$PWD/tessera-cli/target/tessera/bin:$PATH"
tessera serve --resolve
```

Open `http://localhost:8080/` to browse the component showcase. The preview recompiles edits and keeps serving the last good build through compilation errors.

For a minimal two-page application, follow [Getting started](docs/getting-started.md).

## Compile a page

```java
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.page.PageDocument;

void main() {
  var document = PageDocument.of("Hello", Elements.main(h1("Hello"), p("Built with Tessera.")));

  System.out.println(Compiler.forPage().compile(document).html());
}
```

This Java 25 program prints a complete HTML document with an embedded stylesheet. Use [Site compilation](docs/sites.md) to share one stylesheet or split CSS by route and publish to a static host.

## Find an API

[Install the Tessera CLI](docs/cli.md) to search exported Java symbols, read complete examples and resolve diagnostics offline. Release ZIPs include an agent skill and shell completions. Agents can start with `tessera --json schema`.

See [Linked visualizations](docs/visualizations.md) for interactive SVG and HTML timelines. Try `tessera api "live dashboard"` for a rolling chart with a pinned inspector. Try `tessera api waterfall` for a static chart or `tessera api brush` for keyboard and pointer navigation.

Run `tessera api "mobile page outline"` to find an example, `tessera examples show outline` for its source, then `tessera examples check outline` to verify it. Use `tessera api Button.styles` to see a method signature or `tessera api` to list [available tasks](examples/README.md).

Use `./mvnw test` for unit tests. After `tessera browsers install`, run `./mvnw -Pcli clean verify` for browser tests, CLI checks and static analysis. See [Development](docs/development.md) for the Web Image toolchain.

See the [coding agent guide](AGENTS.md) for module choices, API searches and verification commands.

## Documentation

### Start and author

| Goal | Guide |
| --- | --- |
| Run one small example and check it against the public API | [Java examples](examples/README.md) |
| Install the compiler from source, build a two-page site, and publish | [Getting started](docs/getting-started.md) |
| Build portable elements, components, scopes, forms, and identities | [Components](docs/components.md) |
| Build logical data tables with merges, sticky headers, and card mode | [Tables](docs/tables.md) |
| Compose static document features, outlines, footnotes, and page scripts | [Documents](docs/documents.md) |
| Turn Markdown pages with front matter into document content | [Markdown](docs/markdown.md) |
| Configure themes, typed CSS, layout, container queries, and motion | [Styling](docs/styling.md) |
| Call the Java API from Kotlin and enable receiver lambdas | [Kotlin](docs/kotlin.md) |

### Publish and run in the browser

| Goal | Guide |
| --- | --- |
| Configure routes, output modes, assets, links, search, and previews | [Sites](docs/sites.md) |
| Read compiler diagnostics, check rule codes, and trace Java sources | [Diagnostics](docs/diagnostics.md) |
| Compile and mount live Java views through GraalVM Web Image | [Browser rendering](docs/browser-rendering.md) |
| Review supported engines, native platform features, and bundled scripts | [Browser support](docs/browser-support.md) |

### Architecture and contributing

| Goal | Guide |
| --- | --- |
| Understand modules, package boundaries, content families, and CSS layers | [Architecture](docs/architecture.md) |
| Follow static page preparation, site validation, and resource emission | [Compiler internals](docs/compiler.md) |
| Follow DOM reconciliation, commit phases, root lifecycle, and embedded styles | [Browser runtime internals](docs/browser-internals.md) |
| Run builds, quality gates, browser suites, and doc checks | [Development](docs/development.md) |
| Stage and publish a release | [Release guide](RELEASE.md) |

## License

[Apache 2.0](LICENSE).
