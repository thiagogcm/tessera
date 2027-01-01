---
name: tessera
description: Build and debug Tessera sites, Java components and interactive visualizations. Find public APIs, run examples, trace CSS and inspect a Java application with the Tessera CLI.
---

# Work on a Tessera application

Use the installed `tessera` command from a full JDK 25. Check `tessera --json version` against the application's dependencies. The bundled index and examples reflect that release. Repackage after changing Tessera itself. The installed skill includes a [command reference](references/tessera.md).

## Start with a working call

1. Run `tessera --json schema` to discover commands, inputs and effects. Use argument arrays and put `--json` before the command.
2. Search by task with `tessera --json api "latency heatmap"` or by member with `tessera --json api Button.styles`. Quote prefix queries such as `'Button.st*'`. Resolve ambiguous names against the application's imports.
3. Read a complete example with `tessera --json examples show monitor`. Run `tessera --json examples check monitor` to compile and execute the shipped consumer on the classpath and module path.
4. Pass a diagnostic as a single argument to `tessera --json diagnose '[image-dimensions]'`. For a Java type error try `tessera examples show rejected`.

These commands work offline, including in a broken checkout. For a small offline publication use `tessera guide` with a dedicated output directory.

## Write short Java

Copy the style of the examples. In a project with a `module-info.java`, or with `build=javac`, these imports cover a page:

```java
import module java.base;
import module dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

public final class Docs implements SiteProject {
  public SiteDefinition definition() {
    return SiteDefinition.of(
            SiteRoute.of("/", "Home", main(h1("Home"), a("/guide/", "Guide"))),
            SiteRoute.of("/guide", "Guide", main(h1("Guide")).p(rem(2))))
        .withTitleSuffix(" | Docs");
  }
}
```

- Import `dev.nthings.tessera.browser` for live views, and `dev.nthings.tessera.markdown` for Markdown in a Maven project. Without `module-info.java` in a Maven project, import each Tessera type by name.
- In a class with its own `main` method write `Elements.main(...)`. Import `Attributes`, `Condition` and `Field` by full name.
- Pass elements, components, documents and live content to any parent. No adapter is needed.
- Handle a click with `Button.of("Save").onClick(this::save)` or `button("Save").onClick(this::save)`. The view renders after it.
- Put the header, menu and footer of a site in `SiteDefinition.withLayout`.

## Inspect a trusted project

For an editable chart, run `tessera examples create checkout` in a directory where `checkout` does not exist. Review the generated sources and journey before building with Oracle GraalVM and Binaryen. The `build=javac` project compiles with the installed libraries. Omit Maven flags, including `--reuse` and `--resolve`.

Project builds execute application code and default to Maven. Choose the root containing `tessera.properties` with `--project` and select a named site with `--target` if needed. Add `--resolve` only when dependency downloads are intended. After a successful build, `--reuse` skips Maven and uses existing classes. Omit it after edits.

- For repeated measurements run `tessera --json prepare` once. Use `data.snapshot.id` with `inspect --snapshot ID` and `serve --snapshot ID` on the same project and target. These skip compilation and project code. Inspection still runs page scripts. Follow `next` to preserve the ID. Use the ID from `build` to verify the exact release. `prepare --release` runs a new compilation without writing a site directory. After edits prepare again and read the resulting ID.
- For rendering and worker timing, use `tessera --json profile / --snapshot ID --duration 10s` on the same release with each engine. Use `--ready CSS` to wait for a visible element before warmup. Compare `data.metrics.animation`, `canvasWrites`, `writesAfterBatch`, `workers` and `groups` separately. Canvas submissions and animation opportunities cannot tell you the physical display rate.
- For ordered interactions use `tessera --json api journey`. Validate a JSON plan with `tessera --json journey / --snapshot ID --plan FILE`. Review the actions before passing `--run`. Recovery validates without replaying side effects. Screenshots are opt-in and may contain private data.
- In a journey, `measure` records geometry and clipping without scrolling. Use `reveal` explicitly and `waitState` with `inViewport` to check for a positive visible area. Use `waitDecoded` for images and `waitAccessible` for computed roles and names. Use `viewport` to resize. Split a gesture into `pointerDown` with `"pointer":"mouse"` or `"touch"`, `pointerMove`, and `pointerUp` or `pointerCancel` to act in between. A touch needs Chromium.
- Use `checkpoint` with a unique name, one selector and a `properties` array such as `["focused","value","selection"]`. Wait for the application to update, then `compare` by name. Check `measurement.equal` for changed properties. Compare each range endpoint with `value` and a scrolling panel with `scroll` separately.
- Read the top-level `diagnostics` array even after a successful build. Each issue has a `severity`, source location, `rule` and `fix`. Look up the rule with `tessera --json diagnose heading-level-skip`. A non-null `data.editorialRule` identifies a rule the host can configure for an explicit imported content origin.
- List paths with `tessera routes`. Pass a returned path to `tessera explain /forms/` to find the generating Java code.
- Inspect a page with `tessera --json inspect /forms/ --accessibility`. Scope the ARIA tree with a single `--selector`. Read `report.tree` for names, roles and states. Use test data because text and values can appear in results.
- Trace the keyboard with `tessera --json inspect /forms/ --press Tab --press Tab --press Shift+Tab`. Use `--from` for an explicit focus target. Review `viewports[].steps` before measuring the final `--selector`. Activation can submit forms or follow links.
- Measure rendered boxes and distinguish a scrolling panel from page overflow with `tessera --json inspect /navigation/ --layout --selector '[role=tablist], [role=tab]' --width 390 --width 1440`. Compare `report.edgeSpread` for alignment across matched boxes. Use a single match with hover, focus or a property.
- Read `origin.application` for the Java call, `dimensions` for plot geometry and `placement` for where a prepared object was used. Check `placementCaller` when two uses share a helper. Prefer a CSS match’s `writer` to an unrelated placement of the same utility. Treat `context` as a clue only. Follow a `next` command against the same build, then omit `--reuse` to verify an edit.
- Compare declarations with `tessera styles /navigation/ --property font-weight --overrides`. Inspect computed values with `tessera inspect /navigation/ --selector '[role=tab][aria-selected=true]' --property font-weight --width 390 --width 1440`. Inspection runs page scripts. Browser installation and OS package installation are separate, explicit operations.
- Preview with `tessera --json serve --port 0`. Read the URL from the first event. A rebuild error keeps the previous successful site available. Stop the server when done.
- Publish with `tessera build --output target/site`. Both build and guide replace earlier generated output in the chosen directory.
- Run `tessera --json build --sizes` to list published files by size in `data.sizes.files`. Embedded bytes already count toward HTML. Target a stable ID from `data.sizes.bundles[].resources` or `data.sizes.workers[].resources` in journey `waitRequest` and `failOnce` with `"resource":"search.image"` or `"resource":"sum:lib/add.wasm"` in place of `path`. Validation lists route IDs. Compare `startedStep` and `completedStep`. A null `encodedBodyBytes` means unavailable.

## Read the result

Read one UTF-8 JSON document on stdout, or one event per line for serve. Use `data` and `next` on success. On failure read `error.code`, `error.message` and `error.next`. Each suggestion is an argument array. Check the command's effects and run the selected array directly without a shell.
