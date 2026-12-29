# nthings.dev

The site as a Tessera consumer. It has its own Maven parent and resolves Tessera, adf4j and otlp4j from the local Maven repository, so it can move to a repository of its own as it is.

| Directory | Holds |
| --- | --- |
| `lab` | The design tokens, the benches of adf4j and otlp4j and the search with Lucene. It is compiled twice: for the JVM, which writes the benches into their pages, and to WebAssembly, one file for each bench, which runs them there |
| `site` | The pages, the diagrams, the model for the post about verification and the content |
| `worker` | The Cloudflare Worker that serves the files and fetches public Confluence pages for the bench |

## Build

Install Tessera first, from the root of its repository:

```sh
./mvnw -Pwasm -pl tessera,tessera-compiler,tessera-markdown,tessera-browser install
```

Then adf4j and otlp4j, each from the root of its repository. The bench of otlp4j needs a sampler that divides what is too large for the queue after it, and a test fails without one:

```sh
./mvnw -DskipTests install
```

Then, here, with the GraalVM and Binaryen that [browser rendering](../docs/browser-rendering.md#build-and-verify-the-showcase) names:

```sh
just lab      # compile the benches to WebAssembly, a few minutes
just serve    # build the site and serve it at http://localhost:8080
just test     # run Java and Worker tests
```

`just site` clones the documented projects from GitHub into `site/target/sources`. With `just site --local <dir>`, an absolute path, it reads `origin/main` of the clones in that directory instead.

To exercise the published files, install Chromium and Firefox with `just browsers` at the Tessera root. Run `just site` and then `just browser-test` from this directory. The test starts a local HTTP server, follows a compiled example into the public API, and starts all three real WebAssembly images in each browser. It expects the otlp4j transport guide and the `OtlpClient.flush` method.

## Exploring the site

- The front page draws 30 weeks of Git activity. Move the slider to compare projects for a week ending on the displayed date. The build uses full Git history, so a shallow local clone will undercount earlier weeks.
- On a phone, open the project index or **On this page** above the article. On wider screens each becomes a sidebar as soon as it fits.
- **Wrap** keeps long examples within the column. **Copy** reads the source lines, independent of wrapping and annotations. The API links below a compiled example use declaration locations to find the public types behind its names and methods.
- On **Public types**, try `OtlpClient flush`. Search terms can match across the package, type and a member. Matching members open in place. Clear the filter to restore the previous disclosure state, or follow a type link to open the full declaration. Filtering uses the published page and never downloads Lucene.

## The otlp4j bench

`/projects/otlp4j/demo/` runs a complete gateway in the page: a filter, a mapper, a tail sampler, span metrics and an exporter with a queue. Only the shop that sends the traces and the backend that takes them are made up. The gateway is unchanged, so its virtual threads block on locks and queues as on a server; [browser rendering](../docs/browser-rendering.md#wait-in-a-thread) explains how Tessera runs them. The bench does not send telemetry anywhere, and the trace of the visitor's own page load stays in the page too.

The two charts share a rolling minute of shop traffic, grouped by completion time before the sampler decides what to keep. Mean and peak latency use the same seconds as checkout volume. Red ticks indicate errors. Gaps mean no checkout completed that second. The dashed line marks the one-second threshold for the slow rule.

Start Java, choose **10 / s** and send **A slow one**. Choose **Open slowest checkout** and look for **SELECT stock FOR UPDATE** in the waterfall. You can also move over either chart or use the arrow keys and press Enter to inspect one second. **Show samples** offers the same traces in a table. **15 seconds** zooms around a pin or the latest traffic. **Follow latest** restores the rolling minute and keeps the inspector open.

Only the display clock pauses when the history is hidden. Traffic continues. When a trace leaves the list of 200, the history retains the slowest example per second with its last known delivery state. A paused view keeps its snapshot until you resume.

The first view is a recorded checkout generated on the JVM. Start Java in the page and send **A declined card**. Follow **checkout → payment**, then choose **authorize card**. Its row, parent, timing and attributes stay linked as the sampler and backend update. **OTLP bytes** shows the delivered spans encoded together, even when the export queue split them across multiple requests.

Hover or focus **checkout → stock** to see when the request ran. Its row and overview bar light up while the inspector stays on **authorize card**. Activate a service, a row or a bar to pin another span. Selection belongs to this run and stays out of the URL.

The overview always shows the full trace. Drag either way to zoom the waterfall. Escape cancels the drag. With the overview focused, use **+** and **−** to zoom, **←** and **→** to pan and **Home** to reset. **Alt + wheel** zooms around the pointer. **Start** and **End** are native range inputs with time values. **Zoom to span** brings a selection outside the visible range back into view. A new trace starts at its full range.

## The search with Lucene

`/search/` runs Apache Lucene in the page. It finds a word with another ending, with one or two mistakes or inside a Java name, and shows how it got there: what it looks for instead of each word, how the site spells it, and the points that add up to the score of a result. The palette behind Ctrl+K stays the quick way to a page, and needs no download.

The build compiles the site, writes an index of the sections and public types it found, and compiles the site again with the index and with the answer to one query. The page downloads the image and the index when the visitor starts them. Text inside an element with `data-search-ignore`, such as the bar of the page, is in neither search.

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

An example can be a file, statements, members of a class, one expression or `requires` lines of a module, and it can use what the examples before it on the page import and declare. What it takes for granted besides that, such as a running `gateway`, is declared or imported in `site/content/examples/<project>.java`. The class there can extend one from the tests of the project: the examples of adf4j use the context in which adf4j tests them. A project without that file keeps its examples uncompiled.

An example that starts with ```` ```java does-not-compile ```` shows mistakes. Each of its statements has to be rejected, and the page shows what the compiler says about it.

The table rows of `public-api.md` that name types and link to one page say which page explains a type. The descriptions of Java itself come from the sources of the JDK that builds the site, `lib/src.zip`.

## The public types of a project

`/projects/<project>/types/` lists what a project offers: the public types in the packages that its modules export to everyone, with their declarations, members and sealed families. Each type leads to its line in the repository, to the page that explains it and to the pages with an example that uses it. The compiler reads all of this from the documented commit while the site is built. A project whose code has no modules has no such page.

A type or member that has no documentation in the code has none on the page either. Types that only the build of the project generates are missing.

## The loop in the post about verification

Below "Code Is Cheap. Verification Is Not", a small model of the ecosystem in the post has a server with a defect that the reader picks. The build of the site runs `dev.nthings.site.ecosystem` once for each defect and publishes the calls, the checks and the claims that it recorded, so the page needs neither a script nor a download for them. The tests hold the model to what the page says: the server passes its own checks with every defect, and the complete flow finds each defect. The model is not Atacama, and the text of the post is unchanged.

## Content

Each project keeps its documentation in its own `docs/` directory; `site/content/sources.yaml` names the projects. The site reads them from Git and shows the commit it read. Posts and the pages of projects without a repository are in `site/content`.
