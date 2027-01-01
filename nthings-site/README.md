# nthings.dev

The site as a Tessera consumer. It has its own Maven parent and resolves Tessera, adf4j and otlp4j from the local Maven repository, so it can move to a repository of its own as it is.

| Directory | Holds |
| --- | --- |
| `lab` | The design tokens, the benches of adf4j and otlp4j and the search with Lucene. It is compiled twice: for the JVM, which writes the benches into their pages, and to WebAssembly, one file for each bench, which runs them there |
| `site` | The pages, the diagrams, the model for the post about verification and the content |
| `worker` | The Cloudflare Worker that serves the files and fetches public Confluence pages for the bench |

`lab` and `site` are Java modules, so their sources import the Tessera API with `import module`. The lab reads the wire format with OpenTelemetry’s published protobuf descriptors. Only the otlp4j codec needs a qualified export in [lab/pom.xml](lab/pom.xml). The tests, the CLI and Web Image run both modules from the class path.

## Build

From the Tessera repository root with JDK 25, install the libraries and add the matching CLI to PATH.

```sh
./mvnw -Pcli -pl tessera-cli -am clean install -DskipTests -DskipITs
export PATH="$PWD/tessera-cli/target/tessera/bin:$PATH"
```

Install adf4j and otlp4j with `./mvnw -DskipTests install` in each repository. Use otlp4j with typed `TraceId` and `SpanId` values and the `InvalidMessageException` decoder API. The lab uses the same IDs for sampling, delivery, pending spans and chart selection.

From `nthings-site`, use Oracle GraalVM and Binaryen as described in [browser rendering](../docs/browser-rendering.md#build-and-verify-the-showcase). The default build compiles the three benches to WebAssembly and publishes the Worker’s files to `target/site`.

```sh
mkdir -p target
tessera --json build --resolve --sizes > target/release.json
id=$(jq -er '.data.snapshot.id' target/release.json)
tessera serve --snapshot "$id" --port 8080
```

The lab declares each entry and its inputs in [web-images.properties](lab/web-images.properties). Tessera checks the Java classes, resources, dependencies and tools before reusing each `.twi` archive. Edits to one bench rebuild its image. The frame and design classes belong to all three. Only search loads Lucene’s native initialization settings.

If the initial build reaches the CLI time limit, run `./mvnw -pl lab -Pwasm -DskipTests package` first. The next CLI build reuses the completed images.

Use `tessera --json prepare` to build with live Java source references. The instrumented images live in `lab/target/inspection` and release images in `lab/target`. Read the new `data.snapshot.id` after each preparation. A snapshot stays fixed while you edit the project.

The site reads the documented projects from GitHub into `site/target/sources`. To work offline, set `NTHINGS_SOURCES` to a directory containing local clones of adf4j, otlp4j and helm4j. It reads each clone’s `origin/main`.

## Preview under a path

Set `RECONSTRUCTION_URL` on the build to publish this draft under a project path. Keep application routes and CLI journey arguments relative to the site root. Tessera adds the prefix when it publishes links and serves the snapshot.

```sh
RECONSTRUCTION_URL=https://example.org/demos/nthings \
  tessera --json build --resolve --sizes --output target/site-prefix > target/preview.json
id=$(jq -er '.data.snapshot.id' target/preview.json)
tessera serve --snapshot "$id" --port 8080
```

Open `http://localhost:8080/demos/nthings/`. To replay the plans on this build, read the ID from `target/preview.json` in the commands below.

The first pass builds the Lucene index with site-relative links. The final pass sets the public address for navigation, search and link previews. The prefixed preview runs all three labs with local data. Importing a public Confluence page requires the server endpoint. The supplied Cloudflare configuration serves the domain root from `target/site`.

## Activation and download sizes

The directory, snapshot and size report come from one compilation. Keep the ID in `target/release.json` when replaying a release. Regenerating the Lucene index can change its bytes even when the documents stay the same.

```sh
jq '.data.sizes.bundles[] | {page, entry, activationBytes, resources}' target/release.json
```

Each launch button shows `activationBytes` in decimal MB before compression. The calculation covers the launcher and WebAssembly image. Search declares the generated index as `lucene.index`, so the same bundle publishes it and includes it in the label. Tessera counts the shared bootstrap once in the file total. The home page starts none of the lab images.

Each bench has one render method, which writes the published sample and the running view. `Live.when` marks what differs: the sample shows a starter in the status slot, and search shows a launcher where the running view has the live field, under the same ID. Handlers sit on the elements that use them, and the published sample leaves those controls disabled. The editor, search jobs and shop start after the view commits. The effects cancel superseded requests and release the shop subscription. The converter renders the same `CopyButton` for each format before and after activation. A new document, selection or format replaces the button, so an earlier clipboard result cannot overwrite current feedback.

## Verification

```sh
./mvnw verify
(cd worker && node --test 'src/**/*.test.ts')
tessera browsers install chromium
tessera browsers install firefox
./mvnw -pl site -am -Dtest=PublishedIT -Dsurefire.failIfNoSpecifiedTests=false test
```

Run `PublishedIT` after publishing the full site. It serves the actual files on loopback, follows a compiled example to the public API and runs all three WebAssembly images in both browsers. It expects the otlp4j transport guide and the `OtlpClient.flush` method.

### Browser journeys

Use the publication ID from the build. Review each [plan](journeys/) before passing `--run`. Omit that flag to validate the plan and snapshot without installing browser tools.

```sh
id=$(jq -er '.data.snapshot.id' target/release.json)
for engine in chromium firefox; do
  tessera --json journey / --snapshot "$id" --engine "$engine" --plan journeys/appearance.json --run
  tessera --json journey /search/ --snapshot "$id" --engine "$engine" --plan journeys/search.json --run
  tessera --json journey /projects/adf4j/demo/ --snapshot "$id" --engine "$engine" --plan journeys/converter.json --run
  tessera --json journey /projects/otlp4j/demo/ --snapshot "$id" --engine "$engine" --plan journeys/trace.json --run
  tessera --json journey /projects/otlp4j/demo/ --snapshot "$id" --engine "$engine" --plan journeys/history.json --run
done
```

- **Appearance** checks theme and animation preferences through a reload and a change to reduced motion.
- **Search** fails `lucene.image` and `lucene.index` separately. Retry the image by keyboard, edit the query and retry the index. The field must recover its value and focus. Follow the `SdkExporters` result and check that the public type opens in view, including under a project path.
- **Converter** checks the copy control in the sample and live view, verifies that Java output survives a reload at 320 px, then repairs malformed JSON and reads the resulting document.
- **Trace** follows a delayed payment from five spans to seven. It checks the selected stock call, both zoom endpoints and the scroll offset inside the byte table.
- **History** filters for a declined payment, checks the empty latency bucket, opens the matching trace and returns to the same checkout by keyboard.

Read `data.network` for the named resources, HTTP statuses and the steps where requests started and finished. The simulated 503s have no measured transfer size. A successful local response reports its encoded body size when available. Compression and caching can change transfer costs in production.

The published-site tests check that copying the example writes the displayed Java once, both before and after activation. They cover clipboard denial and a separate network failure during WebAssembly activation. They check the readable sample, keyboard retry and transfer of focus to the search field. They also exercise a late clipboard completion after the selected format changes.

Compare the recorded report and live filters on the same publication.

```sh
tessera --json inspect /projects/otlp4j/demo/ --snapshot "$id" --selector '.rates table' --layout --width 390 --width 1440 --engine firefox
tessera --json inspect /projects/otlp4j/demo/ --snapshot "$id" --from 'button#bench-state' --press Enter --selector '.history [aria-label="Checkout filters"]' --accessibility --width 390 --width 1440
```

## Exploring the site

- Start at `/`. **Projects** opens the library catalog, **Writing** lists the posts and **Labs** jumps to the three interactive tools. The gallery is ordinary HTML, CSS and decorative SVG. Opening a lab shows a working example in its initial state. **Run** downloads that lab’s Java image.
- Use **Ctrl K**, **⌘ K** or **/** to search from any page. The full Lucene experiment has its own route at `/search/`.
- The sun switches the site to daylight. The pause control freezes the shifting light. Both choices persist when storage is available. Reduced motion leaves the light still and hides the playback control. The clock follows Belo Horizonte local time in `America/Sao_Paulo`.
- The front page draws 30 weeks of Git activity. Move the slider to compare projects for a week ending on the displayed date. The build uses full Git history, so a shallow local clone will undercount earlier weeks.
- On a phone, open the project index or **On this page** above the article. On wider screens each becomes a sidebar as soon as it fits.
- **Wrap** keeps long examples within the column. **Copy** reads the source lines, independent of wrapping and annotations. The API links below a compiled example use declaration locations to find the public types behind its names and methods.
- On **Public types**, try `OtlpClient flush`. Search terms can match across the package, type and a member. Matching members open in place. Clear the filter to restore the previous disclosure state, or follow a type link to open the full declaration. Filtering uses the published page and never downloads Lucene.

### Appearance and navigation

`Look.java` defines the colors, typography and spacing shared by static pages and running tools. `Shell` adds the shared navigation, search palette and footer. `Home` owns the gallery and activity. `Aurora` uses Tessera’s CSS masks to shape solid colors into soft folds of light. Container queries keep the brightest colors clear of the introduction. CSS keyframes move the folds, and the page pauses them out of view. Neither theme downloads a background image. The compiler scopes these styles and `home.css` to the front page and publishes `shell.css` in the common sheet. The header and favicon share the same folded mark.

To check the path from the main navigation into the labs with the keyboard, inspect the focused link at phone and desktop widths.

```sh
tessera --json inspect / --snapshot "$id" --from 'nav a[href="/#labs"]' --press Enter --press Tab --selector '#labs a:focus' --accessibility --width 390 --width 1440
```

## The adf4j bench

Open `/projects/adf4j/demo/`, run Java and select a block. Choose **Java** and copy the generated builder code. If the browser denies clipboard access, select the text below the button. A copy result applies only to the block and format that requested it.

Switch the document to **ADF JSON** and try an incomplete object. The editor links to the current errors and clears the invalid state when you repair the document. Only the chosen output format persists in local storage. Page URLs and document contents stay out of storage.

## The otlp4j bench

`/projects/otlp4j/demo/` runs a complete gateway in the page: a filter, a mapper, a tail sampler, span metrics and an exporter with a queue. Only the shop that sends the traces and the backend that takes them are made up. The gateway is unchanged, so its virtual threads block on locks and queues as on a server; [browser rendering](../docs/browser-rendering.md#wait-in-a-thread) explains how Tessera runs them. The bench does not send telemetry anywhere, and the trace of the visitor's own page load stays in the page too.

The charts share a rolling minute of shop traffic, grouped by completion time before sampling. Gaps mean no checkout completed that second. The dashed line marks one second and red ticks indicate errors. The median and p95 use every matching checkout in the selected window, including those that never reach the backend.

Start Java, choose **10 / s** and send **A slow one**. Choose **Open slowest checkout** and look for **SELECT stock FOR UPDATE** in the waterfall. You can also move over either chart or use the arrow keys and press Enter to inspect one second. **Show samples** pauses the window and offers the same traces in a table. Focus a time, then use **↑** and **↓** to move through reported seconds or **Home** and **End** for the first and last row. **15 seconds** zooms around a pin or the latest traffic. **Earlier 5 s** and **Later 5 s** move both charts together without changing the duration. **Full minute** restores the complete window. In the samples, an em dash means there was no matching checkout in that second. A slow peak is highlighted at one second or more.

Drag across the overview or adjust **From UTC** and **To UTC**. The overview accepts the arrow keys to pan, **+** and **−** to zoom and **Home** to reset. When an equal number of earlier seconds fits in the minute, dotted lines compare previous peaks and traffic. The tooltip and table show the original UTC times. Missing seconds stay empty. **Follow latest** restores the rolling minute and keeps the inspector open.

Send **A declined card** and **A slow one**. Set **Slowest downstream service** to **Payment** and **Outcome** to **Error**. The selection pauses the window. Both periods count each checkout once, even if its trace never reached the backend. The overview still shows the full traffic. Try **≥1000 ms** to see an empty result and restore **All latencies** to find the decline.

Use **Matching checkout** to choose a request in the selected or previous second. Each entry shows its original UTC time, latency, slowest dependency and outcome. **Open trace** takes you to that exact request. **Back to checkout history** returns to the picker or plot. **Clear filters** keeps the window paused. **Follow latest** resumes the rolling minute with the current filters.

Traffic continues while the display clock is paused or the panel is offscreen. The gateway keeps 200 recent traces and the slowest retired checkout per second for up to a minute. A paused view holds on to the traces available when you paused. An unavailable trace still counts in the statistics. Its entry stays visible with **Open trace** disabled. An open inspector keeps following its trace even after that trace leaves recent history and you resume the rolling minute.

The first view is a recorded checkout generated on the JVM. Start Java in the page and send **A declined card**. Follow **checkout → payment**, then choose **authorize card**. Its row, parent, timing and attributes stay linked as the sampler and backend update. **OTLP bytes** shows the delivered spans encoded together, even when the export queue split them across multiple requests.

To catch a checkout in transit, set **Traffic** to **None**, choose **Delay payment** under **Backend** and send **A declined card**. Five of the seven spans arrive. The waterfall marks the two missing payment spans as **pending**. Select **authorize card** and open **OTLP bytes** to see what is still missing. Select **SELECT stock FOR UPDATE**, scroll the bytes and zoom the waterfall. Choose **Up**. The last two spans arrive in a second request and the inspector keeps your span, zoom and reading position. Return to **authorize card** to inspect the payment bytes.

**OTLP bytes** remembers the chosen inspector for this tab. Its size panel encodes all delivered spans together and compares that protobuf request with the same bytes compressed locally by a dedicated worker. This excludes headers and can differ from the original batches. Selecting another delivered span reuses the comparison. A later delivery replaces it. Raw bytes remain available if compression fails.

Change the system motion preference during traffic. Signals stop immediately with reduced motion. With motion enabled, completion and cancellation events release each wire, so the next signal follows actual traffic.

Each delayed batch occupies one of the two trace export workers until you choose **Up**. With continuous traffic, both workers can be waiting for payment and later checkouts can queue behind them.

Hover or focus **checkout → stock** to see when the request ran. Its row and overview bar light up while the inspector stays on **authorize card**. Activate a service, a row or a bar to pin another span. Selection belongs to this run and stays out of the URL.

The overview always shows the full trace. Drag either way to zoom the waterfall. Escape cancels the drag. With the overview focused, use **+** and **−** to zoom, **←** and **→** to pan and **Home** to reset. **Alt + wheel** zooms around the pointer. **Start** and **End** are native range inputs with time values. **Zoom to span** brings a selection outside the visible range back into view. A new trace starts at its full range.

### Comparing server operations

The report below the waterfall counts every server call before sampling. Changing the chart range or a checkout filter leaves these cumulative counts intact. Start Java, set traffic to **None**, then send **A health probe**, **A declined card** and **A slow one**. Expand the payment row under **Duration**. The bars use the same time buckets across operations. Heights are relative to the busiest bucket in that row. The disclosure lists exact counts.

Sort by **Errors** twice to put failures first, or use **P95 bound** to order by the duration bucket that contains the 95th percentile. The header buttons accept Enter and Space. The breakdown stays with its operation while rows move. On a phone the same controls sit above a stack of labelled cards.

## The search with Lucene

`/search/` runs Apache Lucene in the page. It finds a word with another ending, with one or two mistakes or inside a Java name, and shows how it got there: what it looks for instead of each word, how the site spells it, and the points that add up to the score of a result. The palette behind Ctrl+K stays the quick way to a page, and needs no download.

The build compiles the site, writes an index of the sections and public types it found, and compiles the site again with the index and with the answer to one query. The page downloads the image and the index when the visitor starts them. Text inside an element with `data-search-ignore`, such as the bar of the page, is in neither search.

Typing schedules scoring once per animation frame. Choosing a sample immediately takes precedence over pending edits. If the browser cannot download the index, **Retry search** restores focus to the field and uses the current query.

The index is one binary file, which `Archive` packs and unpacks. Two things make Lucene work in a browser image, both in `dev.nthings.site.lab.search`:

- `Terms` creates the attributes of a token without reflection.
- `SearchIndex` collects the results itself, because the shortcut of `IndexSearcher` uses threads in a way the browser does not have.

`lab/pom.xml` also initializes Lucene while the image is built. The tests run the same search on the JVM and hold the reasons for a result to its score.

## Related sections

A page of the documentation ends with up to three sections of other pages that are about the same things, and the words that both mention. `Related` finds them with Lucene's `MoreLikeThis` between the two compilations of the site, so a visitor downloads only the links.

It compares a page with the sections of its own project. Between projects, and for the few posts there are, the words in common said nothing. A page without a close match shows no sections.

## The examples in the documentation

The site compiles the Java examples of a documentation and stops when one does not compile, with the file and line of each error. Every name in them then shows its type, its declaration and the first sentence of its documentation, and leads to the page that explains it or to the line that declares it. All of this happens while the site is built.

The examples compile against the code of the same commit as the documentation, not against the installed version. The class path only adds what that code depends on, and what its build generates.

An example can be a file, statements, members of a class, one expression or `requires` lines of a module, and it can use what the examples before it on the page import and declare. What it takes for granted besides that, such as a running `gateway`, is declared or imported in `site/content/examples/<project>.java`. The class there can extend one from the tests of the project. A project without that file keeps its examples uncompiled.

An example that starts with ```` ```java does-not-compile ```` shows mistakes. Each of its statements has to be rejected, and the page shows what the compiler says about it.

The table rows of `public-api.md` that name types and link to one page say which page explains a type. The descriptions of Java itself come from the sources of the JDK that builds the site, `lib/src.zip`.

## The public types of a project

`/projects/<project>/types/` lists what a project offers: the public types in the packages that its modules export to everyone, with their declarations, members and sealed families. Each type leads to its line in the repository, to the page that explains it and to the pages with an example that uses it. The compiler reads all of this from the documented commit while the site is built. A project whose code has no modules has no such page.

A type or member that has no documentation in the code has none on the page either. Types that only the build of the project generates are missing.

## The loop in the post about verification

Below "Code Is Cheap. Verification Is Not", a small model of the ecosystem in the post has a server with a defect that the reader picks. The build of the site runs `dev.nthings.site.ecosystem` once for each defect and publishes the calls, the checks and the claims that it recorded, so the page needs neither a script nor a download for them. The tests hold the model to what the page says: the server passes its own checks with every defect, and the complete flow finds each defect. The model is not Atacama, and the text of the post is unchanged.

## Publishing and source locations

The compiler publishes a common stylesheet and adds route CSS as needed. The first pass builds the search index and related sections. Both passes carry the repository origin, original Markdown file and line through to diagnostics. The example checker uses the same source coordinates. A project guide retains its location under `docs/` even when the leading heading supplies the page title. A post retains its original file when front matter gives it a different URL. All content rules remain errors.

## Content

Each project keeps its documentation in its own `docs/` directory; `site/content/sources.yaml` names the projects. The site reads them from Git and shows the commit it read. Posts and the pages of projects without a repository are in `site/content`.
