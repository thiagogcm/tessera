# Try one Tessera task

Run these commands from the repository root with JDK 25, Bash and Just. Each example is a standalone Java program. Copy the imports and the code above its `main` method into your application.

| Task                                                            | Source                                   | Check                         |
| --------------------------------------------------------------- | ---------------------------------------- | ----------------------------- |
| Link two pages and compile their routes together                | [Site](static/example/Site.java)         | `just check-example site`     |
| Label a select and report a server validation error             | [Form](static/example/Form.java)         | `just check-example form`     |
| Add a collapsed outline that links to two sections              | [Outline](static/example/Outline.java)   | `just check-example outline`  |
| Style a sticky rail by heading level and current link           | [Rail](static/example/Rail.java)         | `just check-example rail`     |
| Replace the breadcrumb separator and emphasize the current link | [Trail](static/example/Trail.java)       | `just check-example trail`    |
| Open a drawer with a native button command                      | [Menu](static/example/Menu.java)         | `just check-example menu`     |
| Add a search category and description to a route                | [Metadata](static/example/Metadata.java) | `just check-example metadata` |
| Read an authoring error and compile the fix                     | [Diagnose](static/example/Diagnose.java) | `just check-example diagnose` |
| Trace a selected tab from Java to its computed browser style    | [Inspect](static/example/Inspect.java)   | `just check-example inspect`  |
| Select a style recipe by container size                        | [Responsive](static/example/Responsive.java) | `just check-example responsive` |
| Style the selected tab through a typed part                     | [Tabs](static/example/Tabs.java)         | `just check-example tabs`     |
| Copy and wrap annotated code                                    | [Listing](static/example/Listing.java)   | `just check-example listing`  |
| Keep an image subject in view at two crop ratios                | [Crop](static/example/Crop.java)         | `just check-example crop`     |
| See which edits affect a wrapped host                           | [Capture](static/example/Capture.java)   | `just check-example capture`  |
| Draw overlapping build tasks on one time scale                 | [Waterfall](static/example/Waterfall.java) | `just check-example waterfall` |
| Add chart axes, pause a live feed and pin a sample             | [Monitor](live/example/Monitor.java)     | `just check-example monitor`   |
| Brush an SVG timeline and zoom with native range inputs         | [Brush](live/example/Brush.java)            | `just check-example brush`     |
| Build a component with defaults and typed overrides             | [Metric](static/example/Metric.java)     | `just check-example metric`   |
| Publish a typed styling part on your own scope                  | [Notice](static/example/Notice.java)     | `just check-example notice`   |
| Update Java state on click and request a render                 | [Counter](live/example/Counter.java)     | `just check-example counter`  |

## Find a task or signature

```sh
just api
just api "mobile page outline"
just api TableOfContents
just api Drawer.triggerButton
just api Button.onClick
```

The first command lists the available tasks. A task query prints the checked example, a placement or configuration hint, the source path and the command to run it. Task names are lowercase. For instance, `counter` shows the live example and `Counter` finds the CSS type.

Use the exact Java name for any public type, method or field in the four library modules. Use `Dropdown.Item` or `SearchPalette.Item` when a short name is ambiguous. For an inherited method, query the type you call it on. For example, `just api Button.styles` resolves the return type to `Button`. The lookup for `Button.onClick` describes the native and live choices.

Quote wildcard queries so the shell passes the asterisk through. Use `just api 'Button.st*'` for a prefix or `just api 'Button.*'` for every signature. If you know the member but need its owner, `just api '*.scopeStyles'` lists exact lookup commands, including inherited members.

Task phrases favor the example with the most matching keywords. Method signatures include declared exceptions.

The first lookup compiles the four libraries with Maven and caches the lookup tool under `target/api-tool`. The browser profile supplies Java types without building a Web Image. Later lookups use the local classes until library sources or POMs change. The heading shows the Git revision and marks local edits with `-dirty`. The command uses the JDK compiler to read public, unqualified module exports and runs only in this checkout.

## Find a fix

Run `just api rules` to list diagnostic codes. Use `just api image-dimensions` or
`just api '[image-dimensions]'` to find the check and correction in the
[diagnostics guide](../docs/diagnostics.md). Rule lookup skips the Java build.

| Symptom                                            | Command                       | What to look for                                                                                                |
| -------------------------------------------------- | ----------------------------- | --------------------------------------------------------------------------------------------------------------- |
| Java rejects a parent, part owner or event handler | `just check-example rejected` | The file and line of each rejected call, a valid replacement and a lookup command                               |
| Tessera reports `empty-content-tabs`               | `just api empty-content-tabs` | Build inside `SourceTracking.run` and print each diagnostic with `format()` for its rule, Java location and fix |
| A fetched search link ignores a result slot        | `just api "fetched results"`  | Use `INDEXED_RESULT` for fetched links. Java slots run for authored items                                       |
| A style loses in the browser                       | `just check-example inspect`  | Compare the tree from `PageTree.of` and the declaration history from `explainStyles` with the computed value    |

For the last check, open the generated `target/inspect-example.html` and switch tabs with the arrow keys. The output updates from `BrowserStyles.script()`. The browser console shows matching rules and ancestors. Keep the inspection module on disposable pages. To inspect your own document, replace `page()` and adjust the target selector and property in [Inspect.java](static/example/Inspect.java).

## Choose a parent and a backend

- Use `div("Total")` or `output("42")` for escaped text. Pass elements to compose markup, as in `div(span("Total"), output("42"))`.
- A portable parent accepts portable children. For an automatic outline, pass the outline alongside its host with `DocumentElement.of(host, outline)`. Use `Section.of(id, title)` to register each destination. A plain heading alone does not register an outline entry.
- For a native dialog command, use the drawer's `triggerButton`. For a Java click handler, wrap the button with `LiveElement.of(...)` and call `onClick`. Use `root.update(change)` when the change should trigger another render.
- Use a part published by the component you are styling. For example, `ContentTabs.SELECTED_TAB` belongs to `ContentTabs`. The compiler rejects a `CodeBlock` part in that scope.
- Keep the value returned by `withCategory` or `withDescription`. Each call creates a changed copy.

## What the checks cover

`just check-example` runs all static examples against packaged jars without the browser backend. The runner compiles and executes each set on the classpath and again as a named module, with assertions enabled. Run `just check-example rejected` separately for a numbered guide to [invalid calls](rejected/Rejected.java) and their replacements.

`just check-example counter` selects the browser backend. It builds the live tree on the JVM and checks that construction leaves the counter untouched. Call `mount` from a [Web Image](../docs/browser-rendering.md) to use it in a browser. The JVM check does not dispatch DOM events.

`just check-example brush` checks the gesture example's portable geometry and live range bindings. See [Linked visualizations](../docs/visualizations.md) for the full build and checkout examples and their two-engine tests.

For a complete two-page site, see [Getting started](../docs/getting-started.md).
