# Tessera CLI

Use the CLI to find an example, resolve a Java member or understand a diagnostic. The installed tool reads the API index and Java sources bundled with it. Discovery and bundled checks work in an empty directory or a broken Maven checkout without network access, Git, Maven or a browser. Project inspection compiles and executes a trusted application.

## Install

Use a full JDK 25. Choose a [GitHub release](https://github.com/thiagogcm/tessera/releases) matching your application. Download `tessera-cli-<version>.zip` and `checksums_sha512.txt`. For browser inspection, profiling or journeys, download `tessera-browsers-<version>.zip` from the same release. The CLI works without it.

On Linux, from the download directory, verify the files and install into a new directory. Replace the example version with the release you selected. To verify the signature, use the [release guide](../RELEASE.md#verify-and-recover).

```sh
version=1.0.0
sha512sum --check --ignore-missing checksums_sha512.txt
home="$HOME/.local/opt/tessera-$version"
unzip "tessera-cli-$version.zip" -d "$home"
if [ -f "tessera-browsers-$version.zip" ]; then
  unzip "tessera-browsers-$version.zip" -d "$home/browser"
fi
export PATH="$home/bin:$PATH"
tessera doctor
tessera version
```

Keep `lib` and `examples` next to `bin`. Use `tessera.cmd` on Windows. For an unreleased build, extract `tessera.zip` from the `tessera-cli` CI artifact or build from a checkout.

```sh
./mvnw -Pcli -pl tessera-cli -am package -DskipTests
export PATH="$PWD/tessera-cli/target/tessera/bin:$PATH"
tessera doctor
tessera version
```

The CLI profile compiles the browser library for symbol indexing. It does not build a Web Image. Repackage after library or example edits. Source links use the packaging checkout's HEAD, or main for a source archive without Git. Local edits appear in the index but only committed changes appear at the links.

## Find a working call

```sh
tessera api 'live dashboard'
tessera examples list
tessera examples show monitor
tessera api 'Button.st*'
tessera api '*.scopeStyles'
tessera diagnose '[image-dimensions] page "Gallery" > <img>'
```

Use `tessera api Item` to see possible owners. Choose the owner you imported, then ask for `Dropdown.Item` or `SearchPalette.Item`. A type returns public constructors, factory signatures and member names. Task matches give a summary and suggested source and check commands. Ties list the alternatives. Use `tessera examples show NAME` to read the complete source. Append `.*` for signatures. Follow `--offset` for the next page. Queries are case-sensitive for Java names. The offline index uses javac to match calls and method references to their declarations. A member query such as `TimeSeries.align` puts examples using that member ahead of examples using its type. Task phrases use ranked keywords. Try `tessera api "inspect keyboard focus"` for a runnable inspection command. See the [example guide](../examples/README.md) for more tasks.

Use `tessera --help` or help on a subcommand. The ZIP includes a generated [command reference](#agent-use) and four static scripts in `completions/`. Review the script before installing it. To print a fresh copy from the same Aesh command definitions, run `tessera completion bash` with the desired shell name (`bash`, `zsh`, `fish` or `pwsh`).

| Shell | Install from the extracted directory |
| --- | --- |
| Bash | Run `source completions/tessera.bash` |
| Zsh | Put `completions/_tessera` in a directory on `fpath` before running `compinit` |
| Fish | Copy `completions/tessera.fish` to `~/.config/fish/completions/` |
| PowerShell | Run `. ./completions/tessera.ps1` |

## Verify an example

```sh
tessera examples check monitor
tessera examples check static
tessera examples check live
tessera examples check inspect --output "inspect example.html"
```

Checks compile the shipped source with annotation processing off and execute it with assertions on, first on the classpath and then on the module path. Static and live checks use different libraries. Neither reads or executes the caller's project. The working directory is temporary. Only an explicit `--output` on the Inspect example writes a persistent file. Choose an unused path. Open the HTML and switch tabs to compare authored and computed styles.

Use `tessera examples show rejected` for a guide to common type errors. A JVM check runs the example’s main method on the classpath and module path. A live example can check its data model there. Browser mounting and input require Web Image tests. Use the [Web Image suite](browser-rendering.md) for browser interaction.

## Investigate an editable chart

Run `tessera examples create checkout` with the installed CLI. It writes [the example](../examples/investigation/README.md) into a new directory and returns a build command for review. The project publishes a sample series, starts a Web Image on Enter and recovers from a failed request. The included journey checks focus and retry, then measures the live chart. Edit `Checkout.java` and build again to see the entry decision and updated Java locations. Creating the project runs no application code.

## Compile a standalone Java project

Set `build=javac` and `site=example.Site` in `tessera.properties` for a project using only Tessera and the JDK. Put the Java files in `src/main/java`. Each build compiles a fresh tree with annotation processing disabled against the installed CLI libraries. A root `web-images.properties` opts into [Web Image compilation](browser-rendering.md). Verified pairs are cached under `target` for releases and `target/inspection` for inspection. Use the same root-relative paths in the site definition.

This mode needs no Maven, local artifact repository or framework checkout. Omit `module`, `profile`, `--resolve` and `--reuse`. For third-party libraries, resources or build plugins, use the default Maven build.

## Publish a site

Run `tessera guide` to publish the bundled two-page [guide](getting-started.md) without Maven or a network connection. The output defaults to `target/guide` under the working directory.

Run `tessera build` on a trusted project to compile its entire site with its own theme, assets and header rules. Add `--sources` to include Java source locations during development. The default output is `target/site` below the selected project root. With `--sources` it is `target/inspection/site`. Relative output paths resolve against that root, even when invoking the command from elsewhere.

```sh
tessera guide --output "my guide"
tessera build --resolve
tessera --json build --project "/work/Another site" --output target/public
```

Both commands use [SiteWriter](sites.md) to stage the complete tree in a dedicated directory. A successful rebuild replaces earlier generated files and removes stale ones. Files in a directory the writer does not own are protected. Pick a new directory if publication is refused.

### Replay the files you publish

`build` saves a snapshot of the same compilation it writes to disk. Pass `data.snapshot.id` directly to `inspect`, `profile`, `journey` or `serve`. Running `prepare --release` separately invokes the project definition again. A fresh generation can change identifiers in assets such as a search index, even with `--reuse`.

```sh
tessera --json build --sizes > release.json
id=$(jq -er '.data.snapshot.id' release.json)
tessera inspect / --snapshot "$id" --accessibility
```

Use `build --sources` for a separate inspection publication with authoring locations and declaration history. Keep this output private.

### Find the largest files

```sh
tessera build --sizes
tessera --json build --sizes
```

Add `--sizes` to see [published bytes](sites.md#measure-published-bytes) from the same build. The text report and JSON `data.sizes` give `htmlBytes`, `externalBytes` and `totalBytes`. The `files` list starts with the largest file and gives each emitted path, byte count and HTML flag. Shared files count once. Entries in `embedded` are already in the HTML total. Each item in `bundles` maps stable resource IDs to file paths for an entry on a page. Its `activationBytes` excludes the bootstrap. Each item in `workers` does the same for the files of a [dedicated worker](documents.md#dedicated-module-workers) and adds up their `bytes`. Shared paths count once in the publication total.

For a standalone page, compare inline and external output with `tessera examples show sizes`.

## Preview and recover from an edit

```sh
tessera serve --resolve
tessera --json serve --port 0
tessera serve --watch content
tessera serve --no-watch --port 8081
```

The loopback server uses port 8080 by default. Port 0 requests a free port. It preserves response headers, redirects, assets and custom 404 pages. It includes source locations for inspection. Stop with Ctrl+C.

By default, edits under the site module's `src/main` trigger a new project build and a fresh application JVM. To watch a different source directory, use `--watch` relative to the project root. Restart after changing the project configuration. A failed rebuild leaves the previous version live. The next successful build replaces the snapshot at the same address and reloads open tabs. Choose `--no-watch` for a fixed snapshot without a reload script.

In machine mode, read one JSON response per line. Wait for `data.event` equal to `ready` and read `data.url`. A successful replacement sends `reloaded`. A failed build retains its original error code and follow-up commands. Other reload failures use `preview.rebuild`. The last good site stays available. An initial failure exits with an error.

## Inspect one publication across browsers

Run `tessera api "release snapshot"` for the publication command and its effects, or `tessera api "prepare snapshot"` for authoring evidence. Prepare a trusted project once, then use the ID in `data.snapshot.id` for every comparison. The first suggested command in `next` opens an accessibility inspection of the first route.

```sh
id=$(tessera --json prepare | jq -er '.data.snapshot.id')
tessera inspect /forms/ --snapshot "$id" --engine chromium --accessibility
tessera inspect /navigation/ --snapshot "$id" --engine firefox --selector h1 --property font-size --width 390 --width 1440
tessera --json serve --snapshot "$id" --port 0
```

Use the same `--project` and `--target` for preparation and replay. The ID identifies a complete publication by the digest of its contents. Each response identifies the original CLI build, site class, target, source tracking and image source profile in `data.snapshot.build`. Follow-up inspections preserve the ID. Each viewport starts in a fresh browser context. A pinned preview serves only that publication on loopback with watching disabled.

| Command | What runs |
| --- | --- |
| `prepare` | The configured build and the site definition. Captures HTML, assets, headers, redirects, diagnostics, route-specific declaration histories and the project source path index. |
| `build` | One release compilation writes a directory and a snapshot. `--sizes` reports the file manifest. |
| `prepare --release` | One release compilation saves only the snapshot. Both release commands omit authored locations and style history. |
| `prepare --reuse` | Site definition with existing classes. A release classpath can supply static inspection evidence with live image origins unavailable. |
| `inspect --snapshot ID` | Packaged CLI libraries, loopback server and browser. Page scripts and keyboard actions still run. |
| `profile --snapshot ID` | Packaged CLI libraries, loopback server and browser. Runs page scripts and samples animation, canvas and dedicated worker activity. |
| `serve --snapshot ID` | Packaged CLI libraries and loopback server. Maven, compiled project classes and the site definition stay out of replay. |

During `build` and `prepare` Tessera runs the project on a private copy of its runtime classpath. The snapshot records `data.snapshot.build.runtimeSha256` for the ordered runtime files and Web Image archives in the project and reactor targets. The `images` field under `build` preserves Web Image decisions for replay. It is empty when the build supplied none, including with `--reuse`. Read `data.snapshot.mode` and `data.snapshot.authoringNote` for source availability and recovery. The fingerprint covers compiled inputs. The snapshot ID covers the resulting publication, including data the project reads or generates itself.

One Tessera command at a time can build a project. Pinned replay stays available during a build. On `project.busy`, retry when the other command finishes. `serve` waits for its turn, both to start and after an edit. If an external Maven process replaces inputs during publication, `project.inputsChanged` leaves the previous site and snapshot current. Wait for Maven to finish and use the rebuild command in `error.next`. Keep other project inputs such as content directories stable while building.

Snapshots are local build artifacts in `target/tessera-snapshots` under the project root. Keep them private. Use the same CLI build to replay a snapshot. A failed build or preparation reports the last good ID for that CLI build, target and mode when available. Readers always name an ID and see one complete publication. Cleaning the root target removes saved snapshots. A missing, damaged or incompatible snapshot returns `snapshot.unavailable` with a preparation command in `error.next`. Read the resulting ID before inspecting again.

## Measure rendering and worker activity

Use `tessera api profile` to see the arguments and effects. Compare engines against one release snapshot with the same viewport and warmup. The [browser tools](#inspect-layout-and-computed-css) and selected engines must be installed.

```sh
id=$(tessera --json build | jq -er '.data.snapshot.id')
tessera profile / --snapshot "$id" --warmup 2s --duration 10s
tessera --json profile / --snapshot "$id" --engine firefox --warmup 2s --duration 10s
```

Without `--snapshot`, the command compiles a trusted project in release mode. Each run opens a fresh headless page on loopback at 1280 × 800 CSS pixels by default. Change the viewport with `--width` and `--height`. The browser allows motion and blocks service workers and off-site requests. An optional `--ready 'canvas[width]'` waits for the first CSS match to be visible. Then `--warmup` gives the page time to settle before sampling for `--duration`. Use whole seconds or milliseconds. Warmup defaults to 1s (0ms to 30s) and duration to 5s (100ms to 120s).

For an isolated throughput test, `--uncapped` asks Chromium to disable its frame rate limit and GPU vsync. The JSON result includes `data.uncapped`. These rates can exceed the physical display refresh rate. Compare them only with other uncapped runs. Firefox always uses its normal frame pacing.

Read `data.metrics` in the JSON reply. Rates divide events by the entire requested sample time. Timings give sample count, median, nearest-rank p95 and maximum in milliseconds. A null distribution means there were no observations, for example fewer than two draws for a draw interval.

| Metric | What it measures |
| --- | --- |
| `animation` | The observer's animation frame opportunities, including on an idle page. |
| `callbackMs` | Wall time inside individual application animation callbacks, including synchronous drawing. Several callbacks can run in one frame. |
| `canvasWrites` | Intervals with a common drawing call on a connected 2D, bitmap or WebGL canvas. Several writes and canvases in one animation interval count once. |
| `workers[]` | Messages sent and received per dedicated worker, in creation order. Arbitrary messages have no assumed request and reply pairing. |
| `groups[]` | Completed numerical worker batches, steps counted once per batch, and time from the first send until all partitions reply. |
| `writesAfterBatch` | Canvas write intervals after a completed numerical batch since the prior write. This measures ordering only. Other canvases or a discarded result can affect it. |

For numerical requests and replies observed in the same window, `workers[].roundTripMs` includes both queues. `computeMs` is the duration reported by the worker. `overheadMs` subtracts that duration from the round trip and clamps clock rounding errors at zero. It includes scheduling and serialization. `outputBytes` counts logical bytes of the numerical fields. The report contains neither payloads nor pixels.

Profiling wraps selected browser methods on the main page and adds measurement overhead. Drawing calls may repeat identical pixels. The observer misses rendering inside iframes, worker-owned canvases, WebGPU and DOM or CSS animations. Display presentation rate, missed refreshes and GPU time cannot be inferred from these counts. Compare multiple runs under similar host load.

## Inspect a sequence of interactions

Use `tessera --json api journey` to discover the command, valid actions, preferences, accessible states and a runnable plan. Pass a prepared publication ID and the path to a UTF-8 JSON file. Validation reads the complete plan and snapshot. It needs neither the [browser tools](#inspect-layout-and-computed-css) nor a browser. Review the file before passing `--run`, which starts a fresh browser context on loopback and executes page scripts and actions.

```sh
tessera --json prepare --target web
tessera --json journey /tables/explore/ --target web --snapshot "$id" --plan search.json
tessera --json journey /tables/explore/ --target web --snapshot "$id" --plan search.json --engine firefox --run
```

Here `id` is `data.snapshot.id` from preparation. Save this plan as `search.json` for the interactive table example.

```json
{
  "width": 390, "height": 844, "density": 2,
  "scheme": "dark", "motion": "reduce", "forcedColors": "none",
  "timeoutMs": 15000,
  "steps": [
    {"action": "waitEnabled", "selector": "button#tables--query"},
    {"action": "focus", "selector": "button#tables--query"},
    {"action": "press", "key": "Enter"},
    {"action": "waitState", "selector": "input#tables--query", "state": "focused", "value": "true"},
    {"action": "fill", "selector": "input#tables--query", "value": "ck"},
    {"action": "waitText", "selector": "tbody", "text": "Stock"},
    {"action": "checkpoint", "name": "query", "selector": "input#tables--query", "properties": ["value", "focused", "selection"]},
    {"action": "preferences", "scheme": "light", "motion": "no-preference"},
    {"action": "measure", "selector": "tbody"},
    {"action": "reveal", "selector": "tbody tr:first-child"},
    {"action": "waitState", "selector": "tbody tr:first-child", "state": "inViewport", "value": "true"},
    {"action": "measure", "selector": "tbody tr:first-child"},
    {"action": "compare", "name": "query"}
  ]
}
```

Choose one CSS match per target. A plan takes 1 to 128 steps. Each wait defaults to ten seconds and accepts up to thirty seconds. The whole run has five minutes. A reload keeps the current storage and preferences. A new invocation starts clean.

- `activate` clicks a control. `press` sends a key to the current focus. `select` uses an option value. `drag` takes a source selector and a destination selector in `to`. Use [separate pointer steps](#change-the-page-during-a-gesture) to act in the middle of a gesture.
- `{"action":"viewport","width":844,"height":390}` resizes the viewport and keeps the page, its state and the density.
- `waitRequest` consumes one completed local request with the given `resource` or `path` and numeric HTTP `status`, including completions that arrived during the previous action. Choose exactly one target. Use a stable ID from the starting route’s `data.resources` in validation output or an exact path without an origin, query or fragment. For example, `search.image` names the Wasm file of the `search` bundle and `sum:lib/add.wasm` a file of the worker `sum`. An ID keeps its meaning when an edit changes the hashed path. Both actions resolve IDs against the pinned snapshot, including builds without `--sizes`.
- `{"action":"failOnce","resource":"search.image","status":503}` intercepts the next matching request once. Leading failures are armed before navigation. Unused failures fail the journey. Requests to other origins are blocked by the route handler. Service workers are disabled.
- `waitVisible` checks that the browser renders a visible box. It can be below the fold. Use `waitState` with `inViewport` for positive visible area after clipping, `focusVisible` for keyboard focus indication, `scrolled` for a nonzero offset on the target or `open` for popovers, dialogs and details. State values are strings such as `"true"` and `"false"`.
- `{"action":"waitAccessible","selector":"header button","role":"button","name":"Switch to dark theme"}` checks the computed role and exact accessible name locally. A successful step reports only `accessible: true`.
- `{"action":"waitDecoded","selector":"article img"}` awaits the image’s `decode()` promise and records success and density-corrected natural dimensions in CSS pixels. Reveal a lazy image first. Run a separate plan at each density.
- `measure` reads the target without scrolling. `bounds` and `intersectsViewport` describe the original box. `intersection` gives the rectangle remaining after browser clipping. `clipped` indicates that a clip reduced the portion inside the viewport. `inViewport` requires a positive remaining area with visible CSS visibility. These are geometry checks. An overlay can still obscure a target.
- `scroll` gives horizontal and vertical offsets and overflow in CSS pixels for the page, target and overflow ancestors, innermost first. `reveal` explicitly scrolls an element into view when needed. Reveal a row inside a scrolling panel to move the panel. Measure again for the new position.
- `data.steps` records the actual focus, viewport and current preferences. Each measurement includes control state and the available Java origin. `data` itself names the publication, browser and version, starting viewport and density. `data.network` lists local requests in start order. `resources` contains the IDs for that path on the starting route, possibly several for shared files. `startedStep` and `completedStep` record the steps when Playwright observed the events. Zero denotes initial navigation. A pending request has a null completion. These observations do not establish which action caused a request.
- `publishedBytes` gives the asset length in the snapshot. `encodedBodyBytes` measures the encoded response body Playwright observed, excluding headers. Null means unavailable, including pending, failed and simulated transfers. Routing disables browser caching. A simulated response retains its configured status even when the browser reports a failed transfer. A zero status indicates no response.
- Results omit field contents, text, request bodies and resource URLs. Use test data. `--screenshots NEW_DIRECTORY` records unredacted viewport PNGs at measurement steps. Keep the plan and screenshot directory private.
- On failure inspect the step in `error.message`, completed steps and network evidence. `error.next` suggests validation with the same file, engine, publication and target. Correct the plan, review the validation output and pass `--run` deliberately to repeat the actions.

### Change the page during a gesture

Press, move and release a pointer in separate steps to check the page in between. For example, turn a phone while a finger holds a brush, then let the system take the gesture over:

```json
{
  "width": 390, "height": 844,
  "steps": [
    {"action": "pointerDown", "selector": "#from", "pointer": "touch"},
    {"action": "pointerMove", "selector": "#to"},
    {"action": "waitText", "selector": "output", "text": "Preview"},
    {"action": "viewport", "width": 844, "height": 390},
    {"action": "pointerCancel"},
    {"action": "waitText", "selector": "output", "text": "No selection"}
  ]
}
```

| Action | Effect |
| --- | --- |
| `pointerDown` | Scrolls to the target and presses the middle of its visible part with a `mouse` or a `touch` |
| `pointerMove` | Moves in a straight line to the middle of the visible part of another target, without scrolling |
| `pointerUp` | Releases the pointer |
| `pointerCancel` | Ends a touch with `pointercancel`, as when the system takes it over |

- The page receives trusted events with one pointer ID from press to release, so pointer capture works as it does for a visitor.
- A mouse works in both engines. A touch needs `--engine chromium`. Validation refuses it for Firefox, where Playwright can only tap.
- A touch can also scroll the page. The browser then sends `pointercancel` itself, unless `touchAction` reserves that direction for the application.
- `activate`, `drag`, `reload` and a second `pointerDown` are refused until the pointer is released or cancelled. Keys, waits and measurements work during a gesture.
- These steps emulate input and viewport size in a desktop browser. Check frame pacing and system gestures on a physical device.

### Check what an interaction preserves

`checkpoint` takes a local sample of one target. Give it a unique name of up to 64 characters starting with an ASCII letter and containing letters, digits, underscores or hyphens. Choose at least one property. Duplicate names, unknown properties and references to later steps fail validation before the browser starts.

`compare` reads the original selector and all its properties again. You can compare against the same checkpoint more than once, including across a reload. Wait for the desired application state first. The comparison samples once and fails immediately if a property differs or becomes unavailable. An unsupported property at the checkpoint also fails.

| Property | What must match |
| --- | --- |
| `value` | Current input or textarea value, including a range slider’s position, or the ordered values of selected options. File inputs are excluded. |
| `selection` | Both endpoints and direction of the selection in a text input or textarea. A collapsed selection checks the caret. |
| `focused` | Whether this target has focus. Use `waitState` with `focused` and `"true"` before the checkpoint to establish focus. |
| `selected`, `checked`, `current` | Native option selection, checkbox or radio state, or the corresponding ARIA state. |
| `scroll`, `pageScroll` | Exact horizontal and vertical offsets of this element or of the document, respectively. |

For two sliders, make a separate checkpoint with `["value"]` for each endpoint. For a scrollable table, reveal a row, check `scrolled` on its panel and save `["scroll"]` on that panel. A later action can scroll the document independently.

The `compare` step reports `measurement.checkpointStep` and a boolean per property in `measurement.equal`. For example, `{"value":true,"selection":false}` means the text stayed the same but its selection changed. The CLI keeps names, selectors and sampled field values out of the report. Failure stops the journey and offers the same validation command as other failed steps.

## Inspect a trusted Maven site

Run the following commands from the Tessera checkout after installing the CLI. The first invocation allows Maven to resolve the build plugins and dependencies. Subsequent commands use Maven's offline mode by default.

```sh
tessera routes --resolve
tessera explain /overlays/
tessera styles /navigation/ --property font-weight --overrides
tessera styles /forms/ --token --control-font-size
tessera --json routes --project "/work/Another site"
```

**Use project commands only on code you trust.** Builds execute the project's Java code. The default build also runs Maven. It writes build outputs under the selected project. Maven's offline flag restricts artifact resolution. The wrapper may still download Maven itself and project code can access the network. The worker process separates the project's output from the CLI response. It has the caller's permissions. Its classpath holds the project, the CLI JAR and Gson, plus Playwright when a command measures in a browser.

Without `--snapshot`, each `inspect` invocation traces the selected route while compiling the site once. All requested widths use that same snapshot. For a live page with a matching static fallback, add `--ready 'svg[role=slider]'` or another selector unique to the ready view. The browser waits for it to be visible before matching the target. JSON includes the readiness selector and input state.

To inspect another site, depend on the same version of `tessera-compiler` as the CLI. Add a public [SiteProject](../tessera-compiler/src/main/java/dev/nthings/tessera/compiler/SiteProject.java) implementation with a public no-argument constructor. Build fresh pages in `definition()` so the compiler can record the original source lines and overwritten declarations. Override `compiler()` if the site uses a custom theme or document styles. The [showcase](../tessera-showcase/src/main/java/dev/nthings/tessera/showcase/ShowcaseSite.java) uses this same entry point for publication.

```java
package sample;

import module dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.*;

public final class Docs implements SiteProject {
  public SiteDefinition definition() {
    return SiteDefinition.of(SiteRoute.of("/", "Docs", main(h1("Docs"))));
  }
}
```

Add `tessera.properties` beside the root `pom.xml`. A single-module project needs only the first line. For a reactor, set `module` to the site directory relative to the root.

```properties
site=sample.Docs
module=docs
```

Supply the root with `--project` or run from it. The CLI uses the project's Maven wrapper when present and otherwise looks for Maven on PATH. It runs `package` with tests skipped for the module and its reactor dependencies, then launches a separate JVM with the CLI's JDK, the module's standard `target/classes` and Maven's runtime dependencies. Project code should leave the process running until inspection returns.

Use `routes` for published paths and titles, `explain` for the expanded element tree and `styles` for authored CSS. Combine `--key`, `--token`, `--property` and `--overrides` to narrow the report. See [diagnostics](diagnostics.md#explain-a-style) for the distinction between declaration history and browser-computed values.

## Work with multiple sites

Use a named target when two applications share one Maven root. Each name selects its own site class, module and optional Maven profile. The default site uses unprefixed keys. Names start with a letter or digit and may also contain underscores and hyphens. This checkout adds a Web Image target.

```properties
web.site=dev.nthings.tessera.browser.example.PublishedWeb
web.module=tessera-browser-showcase
web.profile=wasm
```

```sh
tessera build --target web --resolve --output target/web
tessera routes --target web --reuse
tessera inspect /monitor/static/ --target web --reuse --selector h1 --property font-size
tessera --json serve --target web --reuse --port 0
```

Only the Web Image build requires [Oracle GraalVM and Binaryen](browser-rendering.md). After a successful project command, `--reuse` skips Maven, loads the existing classes and still executes the application. Use `prepare` and `--snapshot` to keep the exact published pages across routes and browsers. The preview is fixed in this mode. Omit `--reuse` to pick up source changes. A clean build directory requires a new build. Use separate output directories to keep both publications.

## Inspect accessible names and roles

```sh
tessera --json inspect /forms/ --accessibility --width 390 --width 1440
tessera inspect /monitor/ --target web --reuse --accessibility \
  --ready 'svg[role=slider]' --selector '[aria-label="Selected interval"]' --engine firefox
```

Use `--accessibility` for the body or give `--selector` one subtree. Each viewport's
`report.tree` contains Playwright's ARIA snapshot with roles, computed names, states,
text and nested children. A hidden match can have an empty tree. A missing match
returns `selector.count`. The report gives the target's Java location when available.
Read the indented view in the terminal or process the JSON tree directly. Use test
data because visible text and form values can appear in the snapshot.

Use these observations to check labels and content in context. A snapshot cannot
establish WCAG conformance or predict what a particular screen reader will speak.

## Follow the keyboard through a page

```sh
tessera inspect /forms/ --press Tab --press Tab --press Shift+Tab
tessera --json inspect /overlays/ --from '#modal button[command="show-modal"]' \
  --press Enter --press Escape --engine firefox
tessera --json inspect /monitor/ --target web --reuse --ready 'svg[role=slider]' \
  --from summary --press Enter --press Tab --press Tab --press ArrowDown --press Enter \
  --accessibility --selector 'dialog:modal' --width 390 --width 1440
```

Each width starts with a fresh context. Use `--ready` to wait for a live view.
Without `--from`, the first key starts wherever the page left focus. Use `--from`
to focus one CSS match explicitly. It can reach a control outside the normal tab
order, so omit it to test whether a reader can tab to the control.

Repeat `--press` in order using Playwright key names. `data.viewports[].steps`
records the starting focus with a null key followed by one entry per keystroke.
Each step includes the observed local URL, including any fragment. Fragment links keep
the same document. A full navigation or reload stops the sequence with
`keyboard.navigation` so a destination can never inherit the original route’s styles.
For a local destination, use the suggested inspection to start there without replaying the keys.
A null `focus` means no page control held focus. Read `accessibility.tree` for the
focused control's label and role. The trace includes one level of children. Use an
explicit accessibility snapshot for the full tree. `focus` also reports modal containment, slider
value text, active descendant IDs, native disclosure state and whether the
control matches `:focus-visible`. Check the actual outline separately.

Use keys on their own or combine them with a final `--accessibility`, `--layout`
or `--property` measurement. The final `--selector` and `--state` apply **after**
the keys. A dialog can open outside its trigger's subtree. Each step lets the
browser paint before sampling. Network requests may still be pending. Keys can
activate links and submit forms, so choose test data and trusted projects.

## Inspect layout and computed CSS

The Maven package includes a separate `browser/` directory for Playwright. The small CLI ZIP omits it. Extract the matching browser tools ZIP from the [installation steps](#install) or the `tessera-browsers` CI artifact into `browser/` next to `bin/`. Only `browsers install` downloads browser executables. Specify an engine to install just that one or omit it for both. Add `--with-deps` only when you also intend to install OS packages.

```sh
tessera browsers install firefox
tessera --json inspect /navigation/ --selector '[role=tab][aria-selected=true]' \
  --property font-weight --width 390 --width 1440 --engine firefox --state focus
```

To measure a group in the same rendering pass, use `--layout` in place of `--property`.
For example, measure the tab strip and its controls at two widths.

```sh
tessera --json inspect /navigation/ --layout --selector '[role=tablist], [role=tab]' --width 390 --width 1440
```

`data.stylesheets` lists the generated stylesheet URLs in cascade order for the inspected route.
Each `data.viewports[].report` gives the available `viewportWidth`, document `pageOverflowX` and
`boxes` in document order. Positions are relative to the viewport in CSS pixels. Width and height
include borders and transforms. `hasBox` distinguishes a missing layout box from a zero-sized one.
Each box includes a structured `origin` when available. The first
few boxes provide unique selectors for a follow-up inspection. A shared follow-up
requires a unique ID or label with matching origin evidence across all widths.
For positional selectors or changing subjects, each command measures one viewport.
Element overflow is the excess of scroll size over client size on each axis. A scrollable table
can have horizontal overflow while the page fits. This alone does not establish clipping or visibility.
Property inspection, hover and focus require exactly one match.

To compare edges, select the two drawing surfaces together. On the published browser showcase run

```sh
tessera --json inspect /monitor/static/ --target web --reuse --layout \
  --selector 'svg[aria-label="Response time"], svg[aria-label="Requests per second"]' \
  --width 280 --width 1440
```

Read `report.edgeSpread.left` and `right` for the distance between the most widely separated
left edges and right edges at each width. Zero on both means equal horizontal bounds.
For a row of panels, compare `top` and `bottom`. Values retain fractional CSS pixels.
The report counts boxes that occupy layout space, including elements with hidden visibility.
It excludes nodes without a box and returns `null` when fewer than two boxes remain.
The individual measurements and Java locations identify which panels differ.

Run this on a trusted project. The worker compiles the application, serves it on loopback and executes its page scripts. Each width gets a fresh browser context. Compare `data.viewports[].report.computed` with the matching Java placements in `authored`. A missing browser returns an installation command in `error.next`. See [browser diagnostics](diagnostics.md#compare-live-styles-across-widths) for hover, inheritance and cascade limitations.

### Follow a measurement to Java

On a trusted Web Image project configured for [source tracing](diagnostics.md#trace-live-web-images), start with a fresh build. The first command builds a development image and waits for the interactive SVG. The second uses the same assets to inspect the active width rule.

```sh
tessera --json inspect /monitor/ --target web --width 390 \
  --ready 'svg[aria-label="Requests per second"][role=slider]' \
  --layout --selector 'svg[aria-label="Response time"], svg[aria-label="Requests per second"]'

tessera --json inspect /monitor/ --target web --reuse --width 390 \
  --ready 'svg[aria-label="Requests per second"][role=slider]' \
  --selector 'svg[aria-label="Requests per second"]' --property inline-size
```

Read `origin` on a layout box, a CSS node, an accessibility report or a keyboard step’s `accessibility` report. Each site names the binary Java type, member, source file and line. The CLI adds `path` when it finds a unique package-qualified source in the project's Maven source roots.

| Question | Evidence |
| --- | --- |
| Which plot did I select? | `application` points to the chart definition. `renderer` identifies the shared SVG helper. |
| Which height did the application request? | `dimensions` points to the plot constructor. Check `block-size` for CSS overrides. |
| Where does this copy appear? | `placement` identifies the call using it. `caller` and `placementCaller` distinguish calls through shared methods. |
| Why does the plot fill its column? | A matching `inline-size` rule can show `100%` and its `writer`. Compare the parent and nearest grid or flex ancestor in `sizeContext`. |
| What if the page lacks source metadata? | An `unknown` status can include a tracked ancestor under `context`. This leaves the element's creator unresolved. |

Follow an argument array from `next` to repeat the same viewport, readiness condition and key sequence. Inspecting a group offers individual targets common to the requested widths. Snapshot follow-ups retain their publication ID. Other follow-ups reuse existing classes. After editing Java, run `prepare` again or inspect without `--reuse`.

Fresh `prepare`, `serve`, `inspect` and `build --sources` commands set the Maven property `tessera.sources=true`. The showcase stores instrumented images and its development publication under `tessera-browser-showcase/target/inspection`. Use the same property to read the matching images from your site project. The CLI keeps separate runtime classpaths. A release reads only release assets. Keep development output local. A previously built release image is still inspectable with `--reuse`, with source information limited to the tracked parts of the page.

## Agent use

```sh
tessera --json schema
tessera --json api 'brush zoom'
tessera --json diagnose '[duplicate-id]'
tessera skill
```

Put `--json` before the command. For finite commands, read a single UTF-8 JSON document on stdout, including on a usage error. Use `v` for the response format, `version` for the library release and `revision` for the source snapshot. Read `data` and optional follow-ups in `next` on success. On failure read `error.code`, `error.message` and `error.next`. Each suggestion is a complete argument array. Pass the chosen array directly to a process API. The CLI never expands argument files.

| Exit | Meaning |
| --- | --- |
| 0 | Success |
| 1 | Unexpected failure |
| 2 | Invalid command or arguments |
| 3 | Missing or ambiguous lookup target |
| 4 | A requested check or project operation failed |

The ZIP includes `skills/tessera/SKILL.md` and `skills/tessera/references/tessera.md`. Copy the entire `skills/tessera` directory to your agent’s skills directory to install both. For a text-only workflow, `tessera skill` prints the standalone instructions without writing any files. Schema version 2 lists default values, valid choices, conflicting flags and effects. Run `tessera --json schema` to read it. The reference, schema and completions all use the same Aesh declarations.

Compilation results include a top-level `diagnostics` array in JSON. Each issue has a `severity` (`WARNING` or `ERROR`), `rule`, `message`, `fix`, `location` and optional `firstOccurrence`.
A warning-only build publishes the site and exits with 0. A rejected build exits with 4, includes both severities and leaves the last published site intact. The preview's ready and reload events also carry compilation diagnostics.

Run `tessera --json diagnose heading-level-skip` to look up `data.editorialRule`.
A non-null value names a rule a project can [configure for a specific content origin](diagnostics.md#warn-on-imported-content). Configure the project's `Compiler` in Java so the CLI, preview and application use the same policy.

## Maintain the catalog

Edit [rules.json](../tessera-cli/src/main/resources/rules.json), repackage and run `tessera diagnose > docs/rules.md` to refresh the [rule reference](rules.md). The offline reader uses the structured records directly. The Java indexer uses javac on the four library modules to resolve inherited signatures and public, unqualified exports. Run `./mvnw -Pcli -pl tessera-cli -am verify` to exercise the installed commands.

## Explain Web Image builds

A Maven project using [WebImageBuild](browser-rendering.md#rebuild-one-web-image) reports a decision for each entry. Fresh project commands such as `tessera --json prepare` return `images` with `entry`, `action` (`reuse` or `rebuild`) and `reason`. An empty list means the command received no image decisions. Pinned inspection reads the prepared publication directly.
