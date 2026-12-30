# Try one Tessera task

Run `tessera examples create checkout` to edit the [latency investigation](investigation/README.md), compile a Web Image and trace a failed request back to a Java view.

Use the [installed CLI](../docs/cli.md) with JDK 25. Use `tessera examples check live` or `tessera examples check static` for a whole group. Each example is a standalone Java program. Copy the imports and the code above its `main` method into your application.

| Task                                                            | Source                                   | Check                         |
| --------------------------------------------------------------- | ---------------------------------------- | ----------------------------- |
| Publish the two-page guide with a theme and search             | [Guide](static/example/Guide.java)       | `tessera examples check guide`    |
| Link two pages and optionally self-host font subsets                | [Site](static/example/Site.java)         | `tessera examples check site`     |
| Compare standalone HTML with external scripts and styles       | [Sizes](static/example/Sizes.java)       | `tessera examples check sizes`    |
| Label a select and report a server validation error             | [Form](static/example/Form.java)         | `tessera examples check form`     |
| Add a collapsed outline that links to two sections              | [Outline](static/example/Outline.java)   | `tessera examples check outline`  |
| Style a sticky rail by heading level and current link           | [Rail](static/example/Rail.java)         | `tessera examples check rail`     |
| Replace the breadcrumb separator and emphasize the current link | [Trail](static/example/Trail.java)       | `tessera examples check trail`    |
| Open a drawer with a native button command                      | [Menu](static/example/Menu.java)         | `tessera examples check menu`     |
| Add a search category and description to a route                | [Metadata](static/example/Metadata.java) | `tessera examples check metadata` |
| Read an authoring error and compile the fix                     | [Diagnose](static/example/Diagnose.java) | `tessera examples check diagnose` |
| Publish a dedicated worker with a shared helper                 | [Workers](static/example/Workers.java)   | `tessera examples check workers`  |
| Send bytes to that worker from a live Java application         | [WorkerClient](live/example/WorkerClient.java) | `tessera examples check workerclient` |
| Trace a selected tab from Java to its computed browser style    | [Inspect](static/example/Inspect.java)   | `tessera examples check inspect --output inspect-example.html`  |
| Select a style recipe by container size                        | [Responsive](static/example/Responsive.java) | `tessera examples check responsive` |
| Style the selected tab through a typed part                     | [Tabs](static/example/Tabs.java)         | `tessera examples check tabs`     |
| Copy and wrap annotated code                                    | [Listing](static/example/Listing.java)   | `tessera examples check listing`  |
| Generate responsive image files and preload a hero             | [Images](static/example/Images.java)      | `tessera examples check images`   |
| Keep an image subject in view at two crop ratios                | [Crop](static/example/Crop.java)         | `tessera examples check crop`     |
| See which edits affect a wrapped host                           | [Capture](static/example/Capture.java)   | `tessera examples check capture`  |
| Sort records and style a cell from its value                  | [Columns](static/example/Columns.java)     | `tessera examples check columns`   |
| Distinguish zero requests from a missing report in a table     | [Samples](static/example/Samples.java)     | `tessera examples check samples`   |
| Draw overlapping build tasks on one time scale                 | [Waterfall](static/example/Waterfall.java) | `tessera examples check waterfall` |
| Compare equal periods and annotate a chart                  | [Comparison](static/example/Comparison.java) | `tessera examples check comparison` |
| Cross-filter checkouts by service, result and duration        | [Checkouts](static/example/Checkouts.java) | `tessera examples check checkouts` |
| Sort a live report with pointer or keyboard                    | [Sorting](live/example/Sorting.java)     | `tessera examples check sorting`   |
| Bind native filter menus and count available alternatives      | [Filters](live/example/Filters.java)     | `tessera examples check filters`   |
| Pause a live series, brush a range and inspect its heatmap     | [Monitor](live/example/Monitor.java)     | `tessera examples check monitor`   |
| Follow reduced motion and system color preferences                | [Preferences](live/example/Preferences.java) | `tessera examples check preferences` |
| Finish a CSS animation on completion or cancellation             | [Motion](live/example/Motion.java)           | `tessera examples check motion` |
| Brush an SVG timeline and zoom with native range inputs         | [Brush](live/example/Brush.java)            | `tessera examples check brush`     |
| Build a component with defaults and typed overrides             | [Metric](static/example/Metric.java)     | `tessera examples check metric`   |
| Publish a typed styling part on your own scope                  | [Notice](static/example/Notice.java)     | `tessera examples check notice`   |
| Update Java state on click and request a render                 | [Counter](live/example/Counter.java)     | `tessera examples check counter`  |
| Remember a string across visits or in one tab                  | [Remember](live/example/Remember.java)   | `tessera examples check remember` |

## Find a task or signature

```sh
tessera api
tessera api "mobile page outline"
tessera api TableOfContents
tessera api Drawer.triggerButton
tessera api Button.onClick
```

The first command lists the available tasks. A task query returns guidance and the commands to read and check a matching example. Ties offer more than one example. Task names are lowercase. For instance, `counter` shows the live example and `Counter` finds the CSS type.

Use the exact Java name for any public type, method or field in the four library modules. Use `Dropdown.Item` or `SearchPalette.Item` when a short name is ambiguous. For an inherited method, query the type you call it on. For example, `tessera api Button.styles` resolves the return type to `Button`. The lookup for `Button.onClick` describes the native and live choices.

Quote wildcard queries so the shell passes the asterisk through. Use `tessera api 'Button.st*'` for a prefix or `tessera api 'Button.*'` for every signature. If you know the member but need its owner, `tessera api '*.scopeStyles'` lists exact lookup commands, including inherited members.

Task phrases favor the example with the most matching keywords. Method signatures include declared exceptions.

The installed CLI reads the public Java exports indexed at package time. Use `tessera version` to identify the snapshot. Rebuild after source edits. Large results include the next page command.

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

For the last check, open the generated `inspect-example.html` and switch tabs with the arrow keys. The output updates from `BrowserStyles.script()`. The browser console shows matching rules and ancestors. Keep the inspection module on disposable pages. To inspect your own document, replace `page()` and adjust the target selector and property in [Inspect.java](static/example/Inspect.java).

## Choose a parent and a backend

- Use `div("Total")` or `output("42")` for escaped text. Pass elements to compose markup, as in `div(span("Total"), output("42"))`.
- A portable parent accepts portable children. For an automatic outline, pass the outline alongside its host with `DocumentElement.of(host, outline)`. Use `Section.of(id, title)` to register each destination. A plain heading alone does not register an outline entry.
- For a native dialog command, use the drawer's `triggerButton`. For a Java click handler, wrap the button with `LiveElement.of(...)` and call `onClick`. Use `root.update(change)` when the change should trigger another render.
- Use a part published by the component you are styling. For example, `ContentTabs.SELECTED_TAB` belongs to `ContentTabs`. The compiler rejects a `CodeBlock` part in that scope.
- Keep the value returned by `withCategory` or `withDescription`. Each call creates a changed copy.

## What the checks cover

`tessera examples check static` runs all static examples against packaged jars without the browser backend. The runner compiles and executes each set on the classpath and again as a named module, with assertions enabled. Run `tessera examples show rejected` separately for a guide to [invalid calls](rejected/Rejected.java) and their replacements.

`tessera examples check counter` selects the browser backend. It builds the live tree on the JVM and checks that construction leaves the counter untouched. Call `mount` from a [Web Image](../docs/browser-rendering.md) to use it in a browser. The JVM check does not dispatch DOM events.

`tessera examples check workers` checks the same worker published externally and inline. Run `tessera examples check workerclient` to build its live Java client. Both clients send bytes and receive a text total. For a complete application, see [WorkerDemo](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/WorkerDemo.java) and [worker messaging](../docs/browser-rendering.md#compute-in-a-dedicated-worker).

`tessera examples check brush` checks the gesture example's portable geometry and live range bindings. See [Linked visualizations](../docs/visualizations.md) for the full build and checkout examples and their two-engine tests.

For a complete two-page site, see [Getting started](../docs/getting-started.md).
