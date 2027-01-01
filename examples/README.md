# Try one Tessera task

Run `tessera examples create checkout` to edit the [latency investigation](investigation/README.md), compile a Web Image and trace a failed request back to a Java view.

Run [Phase Space](phase-space/README.md) to drive a live particle plot and an SVG trace from four Java workers.

Use the [installed CLI](../docs/cli.md) with JDK 25. Check one example with its name in lowercase, as in `tessera examples check guide`. Use `tessera examples check live` or `tessera examples check static` for a whole group. For Inspect, add `--output inspect-example.html` to keep the page it writes. Each example is a standalone Java program. Copy the imports and the code above its `main` method into your application. The `import module` lines need a [module descriptor](../docs/getting-started.md#add-tessera-to-a-maven-project) in a Maven project.

| Task                                                            | Source |
| --------------------------------------------------------------- | ------ |
| Publish the two-page guide with a theme and search              | [Guide](static/example/Guide.java) |
| Link two pages and optionally self-host font subsets            | [Site](static/example/Site.java) |
| Compare standalone HTML with external scripts and styles        | [Sizes](static/example/Sizes.java) |
| Label a select and report a server validation error             | [Form](static/example/Form.java) |
| Add a collapsed outline that links to two sections              | [Outline](static/example/Outline.java) |
| Style a sticky rail by heading level and current link           | [Rail](static/example/Rail.java) |
| Replace the breadcrumb separator and emphasize the current link | [Trail](static/example/Trail.java) |
| Open a drawer with a native button command                      | [Menu](static/example/Menu.java) |
| Add a search category and description to a route                | [Metadata](static/example/Metadata.java) |
| Read an authoring error and compile the fix                     | [Diagnose](static/example/Diagnose.java) |
| Publish a dedicated worker with a shared helper                 | [Workers](static/example/Workers.java) |
| Send bytes to that worker from a live Java application          | [WorkerClient](live/example/WorkerClient.java) |
| Trace a selected tab from Java to its computed browser style    | [Inspect](static/example/Inspect.java) |
| Select a style recipe by container size                         | [Responsive](static/example/Responsive.java) |
| Style the selected tab through a typed part                     | [Tabs](static/example/Tabs.java) |
| Copy and wrap annotated code                                    | [Listing](static/example/Listing.java) |
| Generate responsive image files and preload a hero              | [Images](static/example/Images.java) |
| Keep an image subject in view at two crop ratios                | [Crop](static/example/Crop.java) |
| Keep a version of an element while its host changes             | [Capture](static/example/Capture.java) |
| Sort records and style a cell from its value                    | [Columns](static/example/Columns.java) |
| Distinguish zero requests from a missing report in a table      | [Samples](static/example/Samples.java) |
| Draw overlapping build tasks on one time scale                  | [Waterfall](static/example/Waterfall.java) |
| Compare equal periods and annotate a chart                      | [Comparison](static/example/Comparison.java) |
| Cross-filter checkouts by service, result and duration          | [Checkouts](static/example/Checkouts.java) |
| Sort a live report with pointer or keyboard                     | [Sorting](live/example/Sorting.java) |
| Bind native filter menus and count available alternatives       | [Filters](live/example/Filters.java) |
| Pause a live series, brush a range and inspect its heatmap      | [Monitor](live/example/Monitor.java) |
| Follow reduced motion and system color preferences              | [Preferences](live/example/Preferences.java) |
| Finish a CSS animation on completion or cancellation            | [Motion](live/example/Motion.java) |
| Brush an SVG timeline and zoom with native range inputs         | [Brush](live/example/Brush.java) |
| Build a component with defaults and typed overrides             | [Metric](static/example/Metric.java) |
| Publish a typed styling part on your own scope                  | [Notice](static/example/Notice.java) |
| Update Java state on click and request a render                 | [Counter](live/example/Counter.java) |
| Remember a string across visits or in one tab                   | [Remember](live/example/Remember.java) |

## Find a task or signature

```sh
tessera api
tessera api "mobile page outline"
tessera api TableOfContents
tessera api Drawer.triggerButton
tessera api Button.onClick
```

The first command lists the available tasks. Task names are lowercase. For instance, `counter` shows the live example and `Counter` finds the CSS type.

For an inherited method, query the type you call it on. For example, `tessera api Button.styles` resolves the return type to `Button`. The lookup for `Button.onClick` describes the native and live choices. See [Find a working call](../docs/cli.md#find-a-working-call) for wildcards, ambiguous names and paging.

## Find a fix

Run `tessera diagnose` to list diagnostic codes. Use `tessera diagnose image-dimensions` or
`tessera diagnose '[image-dimensions]'` to find the check and correction in the
[diagnostics guide](../docs/diagnostics.md). Rule lookup skips the Java build.

| Symptom                                            | Command                       | What to look for                                                                                                |
| -------------------------------------------------- | ----------------------------- | --------------------------------------------------------------------------------------------------------------- |
| Java rejects a parent, part owner or event handler | `tessera examples show rejected` | Each rejected call, a valid replacement and a lookup command                               |
| Tessera reports `empty-content-tabs`               | `tessera diagnose empty-content-tabs` | Build inside `SourceTracking.run` and print each diagnostic with `format()` for its rule, Java location and fix |
| A fetched search link ignores a result slot        | `tessera api "fetched results"`  | Use `INDEXED_RESULT` for fetched links. Java slots run for authored items                                       |
| A style loses in the browser                       | `tessera examples check inspect --output inspect-example.html`  | Compare the tree from `Inspector.tree` and the declaration history from `Inspector.styles` with the computed value |

For the last check, open the generated `inspect-example.html` and switch tabs with the arrow keys. The output updates from `BrowserStyleReport.script()`. The browser console shows matching rules and ancestors. Keep the inspection module on disposable pages. To inspect your own document, replace `page()` and adjust the target selector and property in [Inspect.java](static/example/Inspect.java).

## Choose a parent and a backend

- Use `div("Total")` or `output("42")` for escaped text. Pass elements to compose markup, as in `div(span("Total"), output("42"))`.
- Any parent accepts any content. For an automatic outline, place a `TableOfContents` in the page. Use `Section.of(id, title)` to register each destination. A plain heading alone does not register an outline entry.
- For a native dialog command, use the drawer's `triggerButton`. For a Java click handler, call `onClick(action)` on the button or any element. The root renders again after the action. For another event, use `LiveElement.of(element).on(event, handler)`.
- Use a part published by the component you are styling. For example, `ContentTabs.SELECTED_TAB` belongs to `ContentTabs`. The compiler rejects a `CodeBlock` part in that scope.
- Keep the value returned by `withCategory` or `withDescription`. Each call creates a changed copy.

## What the checks cover

`tessera examples check static` runs all static examples against packaged jars without the browser backend. The runner compiles and executes each set on the classpath and again as a named module, with assertions enabled. Run `tessera examples show rejected` separately for a guide to [invalid calls](rejected/Rejected.java) and their replacements.

`tessera examples check counter` selects the browser backend. It builds the disabled fallback button on the JVM. Call `mount` from a [Web Image](../docs/browser-rendering.md) to use it in a browser. The JVM check does not dispatch DOM events.

`tessera examples check workers` checks the same worker published externally and inline. Run `tessera examples check workerclient` to build its live Java client. Both clients send bytes and receive a text total. For a complete application, see [WorkerDemo](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/WorkerDemo.java) and [worker messaging](../docs/browser-rendering.md#compute-in-a-dedicated-worker).

`tessera examples check brush` checks that picking a task in the gesture example's plot zooms the range to that task. See [Linked visualizations](../docs/visualizations.md) for the full build and checkout examples and their two-engine tests.

For a complete two-page site, see [Getting started](../docs/getting-started.md).
