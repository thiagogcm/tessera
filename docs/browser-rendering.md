# Browser rendering (experimental)

Build the experimental `tessera-browser` module from source with the opt-in `wasm` profile. It compiles portable Tessera components to WebAssembly through GraalVM Web Image and mounts them as live browser roots. When asked to render, a mounted root reads application state and reconciles the native DOM while preserving focus, selection, and uncontrolled form edits.

A browser root renders the same [`Content`](components.md#place-any-content-in-any-parent) as a page, plus live handlers, form bindings, widget adapters, and effects. A render reports document-only content, such as raw HTML, deferred or late nodes, and document components, as `document-only-content`.

Import live authoring types such as `BrowserEntry`, `BrowserRoot`, `LiveElement` and
`BrowserServices` from `dev.nthings.tessera.browser`, which also contains the live widget adapters.
Import `Events`, `EventOption` and the typed events from `dev.nthings.tessera.browser.event`. Import the time cursor, brushes, rolling displays and facet menus from `dev.nthings.tessera.browser.visualization`. Modular Java applications require `dev.nthings.tessera.browser`, which exports `dev.nthings.tessera` transitively.

## Preview and inspect the Web Image showcase

From the repository root, run `tessera build --target web --resolve --output target/web`. Start a loopback preview with `tessera serve --target web --reuse` and visit `/monitor/` and `/monitor/static/`. For a fresh build after edits, omit `--reuse`. See [multiple CLI sites](cli.md#work-with-multiple-sites) for profile selection and browser inspection.

## Build and verify the showcase

The `wasm` profile requires:

- **Oracle GraalVM 25.6.5.1** on `JAVA_HOME`, matching the `webimage-preview` SDK pinned in [tessera-browser/pom.xml](../tessera-browser/pom.xml).
- Native Image build prerequisites for your platform.
- **Binaryen 119 or later** on `PATH`.
- Playwright browsers installed once via `tessera browsers install`.

The default JVM build does not invoke Web Image or Binaryen. Use the `wasm` profile for the browser showcase.

```sh
# Build both showcase entries and publish the site under tessera-browser-showcase/target/published-web
./mvnw -Pwasm -pl tessera-browser-showcase -am package -DskipTests

# Serve the published files locally (note: jwebserver does not send CSP headers)
jwebserver -b 127.0.0.1 -p 8000 -d tessera-browser-showcase/target/published-web

# Build, publish, and verify real Wasm images with full CSP headers in Chromium and Firefox
./mvnw -Pwasm -pl tessera-browser-showcase -am verify
```

### Explore a build

Open `/build/` for a dependency graph, an overview and a filtered timeline. `/build/static/`
keeps all seven task details and their links available without starting Java.
On the interactive page, follow a task in the graph and another in the timing list.
Back restores the preceding selection and returns focus to the link that opened the next task.

Use `services.element(region).restoreFragmentFocus()` in a keyed effect on a stable container of
ordinary fragment links. On browsers with the Navigation API the effect remembers the
origin per history entry. Native fragment scrolling, URLs, Back and Forward stay under
browser control. The effect leaves focus alone if the link was removed or its destination
changed. Read `fragmentTarget` on mount and in `onFragmentChange` to update the detail
for a deep link. Keep transient selections and zoom out of the history.
Try `tessera api brush` and [Linked visualizations](visualizations.md) for the shared API.

### Explore a checkout trace

Open `/waterfall/static/` for ordinary links and details, `/waterfall/` for the live inspector,
or `/waterfall/compare/` for two independent time windows on the same request. The URL names
one span on the page. The service links count calls in the whole trace by crossing service
boundaries. Child spans overlap their parents, so durations do not add up to the request time.

Start with `tessera api waterfall` for a portable build-task example. In the
[checkout example](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/Checkout.java),
`Interval.key()` identifies a row across sorts while a scoped `ElementRef` links to its details.
[DetailLinks](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/DetailLinks.java)
reads `services.element(ref).fragmentTarget()` after the first commit and on native fragment changes, including Back.
[TimeBrush](../tessera-browser/src/main/java/dev/nthings/tessera/browser/visualization/TimeBrush.java)
keeps pointer movement out of the render loop. It maps the release through the full request
window. Only the detail rows use the zoomed window. The two native sliders reach the same
integer endpoints with the keyboard.

## Publish a browser bundle

Compile your GraalVM Web Image entry with `-H:-AutoRunVM`. On the JVM side, load the generated launcher and `.wasm` image with `GraalWebImage.read` (in `tessera-compiler`, with no dependency on `tessera-browser`) and declare a mount point using `Documents.wasmMount`:

```java
var bundle = GraalWebImage.read("editor", Path.of("editor.js"), Path.of("editor.js.wasm"));
var page =
    Compiler.forPage()
        .withOutputMode(OutputMode.external("/assets/editor"))
        .compile(
            PageDocument.of(
                "Editor",
                Documents.wasmMount(
                    "editor", "editor", bundle, a("/edit/", "Open the static editor"))));
```

```mermaid
sequenceDiagram
    accTitle: Published page to live root bootstrap
    accDescr: The browser loads static HTML with fallback markup, runs the shared bootstrap script with integrity checks, fetches and verifies the Wasm image, and mounts the Java view over the host.
    participant Browser
    participant HTML as Static HTML + Fallback
    participant Boot as wasm-bootstrap.js
    participant Entry as Java BrowserEntry
    Browser->>HTML: Render page and apply CSP headers
    HTML->>Boot: Load bootstrap module (SHA-384)
    Boot->>Boot: Probe WasmGC capability and fetch verified resources
    alt Load or capability fails
        Boot-->>Browser: Report error and keep fallback markup
    else Verification succeeds
        Boot->>Entry: Run launcher with host=view arguments
        Entry->>Browser: Mount BrowserRoot and commit initial view
        Browser-->>Browser: Replace fallback on first successful commit
    end
```

Follow these deployment rules when publishing pages with mounts:

- Publish every asset in `page.assets()` (or `site.assets()`) at its path with matching media types (`.wasm` as `application/wasm`).
- Apply `page.headers()` (or `site.headers()`) to the HTML response. External output uses this Content Security Policy: `default-src 'self'; script-src 'self' 'wasm-unsafe-eval'; style-src 'self' 'sha256-Gf7GwWFMdNGCTu6tqOt5jY3AwXItYXg3NVhcuQZ77QY='; object-src 'none'`. The hash allows the [page transition rule](sites.md#allow-the-page-transition-rule) in the page's head. On a site, a policy you set in `withHeaders` [replaces it](sites.md#replace-the-policy-of-browser-bundle-pages).
- To get the whole application in one HTML document, compile the page with `OutputMode.inline()`. The page holds each launcher and image once, as compressed text, `page.assets()` is empty, and the bootstrap checks the same SHA-384 integrity after decompressing. This mode needs a [more permissive policy](sites.md#hold-everything-in-one-document).
- See [Sites](sites.md#publish-and-preview) for `SiteWriter` and `SitePreviewServer`, which apply compiled headers automatically.

### Choose when the application starts

Pass a `WasmActivation` to `Documents.wasmMount` to decide when the application starts. The bootstrap runs on page load. External output waits for activation to request the launcher and image. Inline output delivers both with the HTML, even under `PRESS`. [Compare the published bytes](sites.md#measure-published-bytes) before choosing an output mode.

| Activation | The application starts |
| --- | --- |
| `LOAD` (default) | As soon as the page has loaded |
| `VISIBLE` | When the host comes near the viewport |
| `PRESS` | When the reader activates a `Documents.wasmStart` button |

```java
Documents.wasmMount(
    "editor",
    "editor",
    bundle,
    WasmActivation.PRESS,
    section(
        Documents.wasmStart("Open the editor (6 MB)"),
        div()
            .blockSize(px(4))
            .inlineSize(WasmBundle.PROGRESS)
            .bg(Tokens.ACCENT_PRIMARY)));
```

- `WasmBundle.PROGRESS` is the downloaded share of the image, from `0%` to `100%`, as a CSS length inside the host. It is `0%` outside a download.
- The host carries `data-tessera-loading` from the start of the download until the application runs or fails. Select it in a scope's styles, as in `:is([data-tessera-loading] *)`, to show the progress.
- Hosts of one bundle start together, at the first activation among them.
- Give each `PRESS` fallback at least one `Documents.wasmStart(label)`. Start buttons are disabled until the bootstrap can respond. Native disclosure buttons, links and editable fields keep their normal behavior. The launch gesture only starts Java.
- A failed download or mount keeps the fallback and offers **Retry**. Retry starts only the failed hosts of that entry. A working sibling keeps its focus, listeners and state. An unsupported browser or a known invalid digest leaves the fallback available. Inspect the console for the resource URL and technical cause.

## Mount a view

In your Web Image entry's `main`, pass a map of view names to mount factories into `BrowserEntry.start(args, views)`. Each view builds its content again on every render:

```java
public final class Editor {
  private String name = "";
  private boolean saved;

  public static void main(String[] args) {
    var editor = new Editor();
    BrowserEntry.start(
        args, Map.of("editor", host -> BrowserRoot.mount(host, _ -> editor.view())));
  }

  Content view() {
    return Elements.main(
        Field.of("Name", Forms.input("name", InputType.TEXT).bindValue(name, text -> name = text)),
        Button.of("Save").onClick(() -> saved = true),
        p(saved ? "Saved " + name : "Not saved"));
  }
}
```

Elements take the common handlers themselves. The root renders again after each one runs:

| Method | On | The handler receives |
| --- | --- | --- |
| `onClick(Runnable)` | Any element and `Button` | Nothing |
| `bindValue(String, Consumer<String>)` | Text inputs, `<textarea>`, single `<select>` | The committed text, after an input method finishes composing |
| `bindChecked(boolean, Consumer<Boolean>)` | Checkbox and radio inputs | The new state |

Wrap the element in [`LiveElement`](#handle-events) for any other event. The function you pass to `BrowserRoot.mount` receives a `LiveContext`. Use its `root()` to call browser services or to request a render.

The same view can [supply the fallback](#show-the-view-before-it-starts) of its mount.

## Schedule updates

Changing a Java field alone leaves the current view in place. `root.update(change)` returns a
`Runnable` that applies the change and requests a render, even if the change throws. Call `.run()`
to apply the change now. After the root closes the action does nothing.

| Where the change happens | When the root renders |
| --- | --- |
| `onClick` | After the action. |
| Handler added with `LiveElement.on` | Only on request. Call `root.invalidate()` after the change. |
| User edit of a control with `bindValue`, `bindChecked` or `bindSelectedValues` | After the edit. Accept the edit in the bound state or the render restores the old value. |
| `services.timeout` or `interval` | After the callback. |
| `services.frame` | After the batch of frame callbacks, before that frame paints. |
| `services.element(ref).simulate` | Model and draw callbacks run on preview frames. A motion preference change requests a render. |
| `services.element(ref).pollVisible` | Only when the poll returns `true`. |
| `submit` on a `services.previewFrame()` slot | No render. Keep one slot per gesture. Only its latest pending task runs in a frame. |
| `services.afterRender` | Scheduling requests a render. The callback runs after the DOM commit and requests no further render. |

A **commit** updates the DOM. A **paint** is when the browser displays it. Use `afterRender`
to focus a newly created element. If that callback also changes state that the view reads,
call `root.invalidate()` again. Pending requests coalesce. A request during a render schedules
another turn. After eight consecutive turns the root yields to paint. After 32 it reports a
runaway and waits for an outside request.

### Advance a model at a fixed rate

A model can take several steps between paints or wait for the next step while an interactive
view keeps drawing. Open `/queue/` in the showcase, press **Jump to peak**, then **Next minute**.
The forecast advances one minute at a time. The bar can move at the display refresh rate.

In an effect, bind a [Simulation](../tessera-browser/src/main/java/dev/nthings/tessera/browser/Simulation.java)
to a stable, visible element. Keep the returned handle for the controls.

```java
var clock = SimulationClock.fixedStep(4).maxBatch(4);
var bar = owner.element(QUEUE);
run = owner.element(PANEL).simulate(clock, batch -> {
  if (batch.reset()) {
    minute = 0;
    waiting = 0;
  }
  for (int i = 0; i < batch.steps(); i++) {
    int arrivals = minute % 20 < 10 ? 5 : 1;
    waiting = Math.max(0, waiting + arrivals - 3);
    minute++;
  }
  root.invalidate();
}, seconds -> draw(bar, seconds));
```

The [complete queue example](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/QueueDemo.java)
uses `previewNumber` to update the bar. The draw callback receives unscaled seconds since the last
active paint opportunity. A pause or the first frame after a suspension gives zero. Use
`root.invalidate()` only for changes the component tree should display.

- `run.speed(2)` doubles the rate of model steps. `pause()` stops automatic advancement,
  `step()` queues one step and leaves playback paused, and `play()` resumes.
  `requestFrame()` redraws a paused model after a view change.
- `reset()` starts a new generation at tick zero, preserving the play state. Each generation
  starts with a reset batch of zero steps. `seek(10)` pauses, resets and replays the first ten
  steps in batches of at most four. Reproducible replay requires restoring the original state,
  seed and inputs in the application. Tessera keeps no model snapshots.
- The clock suspends while the element is offscreen or the page is hidden. It discards time
  spent away. If the user prefers reduced motion at startup or enables it later, the simulation
  pauses until explicit play. Use `reducedMotion()` to skip decorative motion even during play.
- For asynchronous models, pass a readiness predicate before the batch consumer. Return
  `false` while work is outstanding. The clock waits for the initial result before timing
  starts. During playback a slow producer can owe at most one batch of real-time steps.
  Explicit steps and replay wait their turn. Compare the result's `batch.generation()` with
  `run.generation()` before committing it. Signal `run.requestFrame()` when ready again,
  including after discarding an obsolete result. `run.tick()` counts dispatched steps.

### Try a pointer preview

Open [the showcase](#preview-and-inspect-the-web-image-showcase) at `/services/` and press
**Highlight bar**. The click changes the button label and the timer restores it two seconds
later. Drag **Bar width**. The bar follows your pointer while the percentage waits for release.
The arrow keys work too.

[WidthDemo](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/WidthDemo.java)
lets the browser own the slider during the drag. Copy event data while the handler runs.
The queued task uses the sample, never the event.

```java
// Keep preview = Effect.resource(BrowserServices::previewFrame) across renders and place it
// with Live.effect("preview", preview).
slider.onValueChange(value -> {
  var sample = Integer.parseInt(value);
  preview.get().submit(() -> services.element(bar).previewNumber(WIDTH, sample));
}).on(Events.CHANGE, event -> {
  preview.get().cancel();
  width = Integer.parseInt(event.control().value());
  services.afterRender(() -> services.element(bar).clearPreview(WIDTH));
});
```

The bar reads `CssNumber.property(WIDTH)` with a stylesheet default of `CssNumber.of(width)`.
Clearing the preview after the commit reveals the new default. For a custom drag, cancel the
slot and clear its override on cancellation too. If a render can replace the target, use
`services.element(bar).hold()` at the start. Its optional held element keeps `previewNumber`,
`clearPreview` and `releasePointer` on the original node.

## Mount details

- `LiveElement.of(host)` captures the host's current attributes, styles, refs, handlers and child list. Existing child objects stay shared. Bind refs before wrapping. To reflect changing state on the host, create the wrapper inside the render function.
- Pass a theme as the third argument, `BrowserRoot.mount(host, view, theme)`, to replace `Theme.defaults()`. The mount applies the static compiler's [theme contrast check](diagnostics.md#theme-contrast) and throws `IllegalArgumentException` for a failing theme; inside a `BrowserEntry` mount, the failure is reported as a failed mount and the host keeps its fallback content.
- Multiple entries can share a page. Each launcher executes once per attempt for all its participating hosts.
- The first committed render replaces the host's static fallback. A rejected first render preserves the fallback, releases ownership and throws from `mount`. `BrowserEntry` reports it and continues mounting siblings. A rejected update leaves the last committed tree interactive. Calling `root.close()` disposes listeners, effects, styles, and DOM children so the host can be mounted again. A call made while the root renders, as from an effect or a cleanup, takes effect when that render turn ends.
- The replacement keeps the reader's place when fallback and live content render the same IDs. The fallback is compiled in the root's ID scope, so generated and `ElementRef.scoped` IDs carry the host prefix in both: a live control keeps what the user typed, checked, or selected in the fallback control with the same ID, focus on a fallback element moves to the live element with the same ID, and a window scrolled into the host keeps the first visible fallback element with an ID at the same height. A control property bound with `bindValue`, `bindChecked`, or `bindSelectedValues` shows application state instead of what the user entered in the fallback. See [First-commit fallback handoff](browser-internals.md#first-commit-fallback-handoff).
- Generated and `ElementRef.scoped` IDs are prefixed with the host ID. Claiming the host's own ID or an external DOM ID already in use rejects the candidate with `cross-root-id`.

## Handle events

Wrap an element in `LiveElement` to handle any browser event with `on(EventType<E>, Consumer<E>, EventOption...)`:

```java
LiveElement.of(div())
    .on(Events.CLICK, event -> audit(), EventOption.CAPTURE)
    .on(Events.WHEEL, event -> recordScroll(event.deltaY(), event.deltaMode()), EventOption.PASSIVE)
    .child(
        LiveElement.of(a("/help", "Help"))
            .on(
                Events.CLICK,
                event -> {
                  event.preventDefault();
                  openHelp();
                }));
```

- An element keeps the handlers it had before wrapping. Where both handle one event, the element's handler runs first and the options given to `on` apply to both.
- Handlers execute synchronously within native browser dispatch and user activation, so `preventDefault()`, `stopPropagation()`, and gesture-gated operations such as `showModal()` work immediately.
- Each `Events` key determines which event type the handler receives. `BrowserEvent` has mouse,
  pointer, wheel, keyboard, control and motion subtypes. Other events, including those of
  `Events.custom(name)`, arrive as a plain `BrowserEvent`. Compare `type()` when several event types
  share a handler. A type pattern matches every native event, because one object implements the
  whole hierarchy.
- The event types are interfaces without a DOM dependency. Implement one to call a handler from a
  unit test.
- `Events.POINTERDOWN` supplies pointer ID, type, contact size, tilt, pressure and pressed buttons. Match updates by ID and handle `POINTERCANCEL` and `LOSTPOINTERCAPTURE`. Mouse and wheel events share coordinates and modifiers. Wheel deltas use `PIXEL`, `LINE` or `PAGE` units. Preserve browser zoom on Ctrl+wheel.

- `KeyboardEvent.composing()` is `true` for keys that belong to an input method composition, such as the Enter that confirms a candidate. Skip shortcuts while it is `true`.
- Each element keeps one listener per event type and capture phase. Re-renders update the Java handler in place without re-registering when the `EventOption` flags match.
- A `ONCE` listener remains spent across subsequent renders until a render omits it and a later render attaches it again.

For horizontal brushing, give the host `touchAction(TouchAction.PAN_Y_PINCH_ZOOM)`. Call
`services.element(plot).capturePointer(event.pointerId())` during pointer down and use
`services.element(plot).svgPoint(event.clientX(), event.clientY())` on each sample. Skip samples without
an invertible matrix. Match the pointer ID before committing on release. Discard incomplete gestures
on cancellation or lost capture. Use `releasePointer` for an early exit such as Escape.

Use `services.element(plot).bounds()` to position a separate HTML inspector in viewport coordinates.
Register `services.element(plot).observeSize(this::resize)` in an effect with the same lifetime as the
observed node. Recompute placement on scroll and zoom too.

## Bind form values

Declare native reset defaults on portable controls with [`initialValue`, `initialChecked`, or `initialSelectedValues`](components.md#set-form-defaults). Bind a control when application state should decide its current property across renders. Elements bind a value or a checked state with its handler. Use `LiveElement` for a multiple select, or to bind the state and handle edits separately:

```java
var enabled =
    input(InputType.CHECKBOX)
        .initialChecked(true)
        .bindChecked(state.enabled, checked -> state.enabled = checked);

var picks =
    LiveElement.of(
            select()
                .boolAttr("multiple")
                .initialSelectedValues("en")
                .children(
                    option("en", "English"), option("pt", "Portuguese")))
        .bindSelectedValues(state.picks)
        .onSelectedValuesChange(values -> state.picks = values);
```

| `LiveElement` binding | Supported hosts | Typed change callback |
| --- | --- | --- |
| `bindValue(String)` | Editable `<input>`, `<textarea>`, single `<select>` | `onValueChange` (on `input`) |
| `bindChecked(boolean)` | Checkbox or radio `<input>` | `onCheckedChange` (on `change`) |
| `bindSelectedValues(String...)` or `bindSelectedValues(List<String>)` | Multiple `<select>` | `onSelectedValuesChange` (on `input`, in option order) |

```mermaid
stateDiagram-v2
    accTitle: Form control ownership transitions
    accDescr: A mounted control is either browser-owned using initial defaults or application-owned through a live binding, with edits reconciling back to application state and binding removal returning ownership to the browser.
    [*] --> BrowserOwned: Mount with portable defaults
    [*] --> AppOwned: Mount with live binding
    BrowserOwned --> BrowserOwned: User edits or native reset
    BrowserOwned --> AppOwned: Render adds live binding
    AppOwned --> AppOwned: User edit triggers render and reconciles binding
    AppOwned --> BrowserOwned: Render removes live binding (keeps current DOM state)
```

- **IME composition**: Controlled text writes pause while an input method composes text. When composition ends, the control dispatches one more `input` event, so its `input` handlers and `onValueChange` receive the committed text with `composing()` set to `false`. The handler of `bindValue(value, handler)` receives only committed text.
- **Native form reset**: Reset restores the portable insertion defaults, and the next render reapplies any live bindings. Update application state in the form's `reset` handler when reset should clear bound state too.

## Place live content in components

Pass elements with handlers, adapters and effects to `Card`, `Modal`, `ContentTabs` and other components as you pass any content:

```java
private Content order() {
  return Card.of("Order")
      .body(p("Status: " + status))
      .actions(Button.of("Cancel").onClick(this::cancel));
}
```

The content takes the ID scope of the place where it appears. Keyed content keeps its node, focus, and text when it moves among siblings. Set `scopeId(...)` on each component around keyed content. A page reports live content as [`live-outside-root`](rules.md#live-outside-root).

## Show the view before it starts

Give one view to both sides. Pass `view.render()` as the fallback of `Documents.wasmMount`, and mount another instance of the view in the browser. The page then shows the view in its initial state:

```java
final class Filter {
  private String query = "";

  Content render() {
    return section(
        input(InputType.SEARCH)
            .ariaLabel("Filter")
            .bindValue(query, text -> query = text),
        Button.of("Clear").onClick(() -> query = ""));
  }
}

// In the page:
Documents.wasmMount("filter", "filter", bundle, new Filter().render());
// In the browser entry:
var filter = new Filter();
BrowserRoot.mount(host, _ -> filter.render());
```

| In the view | On the page, before the root starts |
| --- | --- |
| Button with a click handler | Disabled |
| Bound control | Shows the bound value |
| Unbound field, link or native disclosure | Works as usual. An unbound field [keeps what the reader typed](#mount-details) |
| `LiveTabs`, `LiveTable` and the other [adapters](#adapt-portable-widgets) | The widget they adapt |
| `Live.when(still, live)` | The content of `still` |
| `Live.effect`, and `Live.when(live)` | Nothing |
| Your own `LiveComponent` or `LiveScope` | The result of its `still()` method, which is empty by default |

On a page that never starts a root, wrap the view in `Documents.still(view.render())`. Without the wrapper, the compiler reports [`live-outside-root`](rules.md#live-outside-root), because the handlers would never run.

### Replace a start button

Use `Live.when` where the two sides differ. Only one side is built. Give both elements the same scoped ID so that focus follows the reader from the start button to the control that replaces it:

```java
Live.when(
    () -> Documents.wasmStart("Search").id(QUERY),
    _ -> input(InputType.SEARCH)
        .id(QUERY)
        .ariaLabel("Search")
        .bindValue(query, text -> query = text))
```

The [search and table example](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/TableDemo.java) uses this pattern beside a table that sorts after activation.

## Adapt portable widgets

Browser roots do not load static component ES modules. Place `CopyButton`, `ColorSchemeToggle`, `ColorSchemeSelect` and elements with `tooltip(...)` as they are: the root runs their behavior. Wrap other interactive widgets with live adapters, which share the same markup and CSS:

| Adapter | Behavior and state ownership |
| --- | --- |
| `LiveTabs.of(tabs)` | Browser owns selection by default; if the selected tab disappears, selection moves to the next enabled tab, then previous, or none. Use `bindSelection(Optional<String>)` and `onSelectionRequest` for application ownership. Give `ContentTabs` an explicit `scopeId`. |
| `LiveField.of(field, bindControl)` | Passes the field's control to `bindControl`. Set `Field.validation(invalid, message)` on each render to toggle the error without resetting the control. |
| `LiveDialog.of(modalOrDrawer)` | Browser owns open state by default; use `bindOpen`, `onOpenRequest`, and `onDismiss` for application ownership. Select `mode(Mode.NON_MODAL)` for non-modal opening; a changed mode applies from the next opening. Closing returns focus to the opener, or to the menu button when a menu item opened the dialog. Use `focusFallback(ref)` when the opener may vanish or cannot take focus; focus the user moved elsewhere stays there. |
| `LiveSearchPalette.of(palette)` | Place `triggerButton()` and the adapter in the root. Preserves query and result focus across list updates, handles arrow keys, and dismisses on Escape or link activation. A browser root does not handle the palette's keyboard shortcuts, so call `shortcuts()` without arguments to keep the trigger from advertising them. |
| `LiveTable.of(table, onOrder)` | Application owns the `TableOrder`. Adds buttons to the sortable headers of a table built with `TableColumns`. A click, Enter or Space passes the next order to `onOrder` and requests a render. See [Add live sorting](tables.md#add-live-sorting). |

```java
var dialog =
    LiveDialog.of(
            Modal.of("Discard changes?")
                .body(p().text("Unsaved changes will be lost.")))
        .bindOpen(state.confirming)
        .onOpenRequest(() -> state.confirming = true)
        .onDismiss(() -> state.confirming = false);

return div(dialog.triggerButton("Discard"), dialog);
```

- A color scheme picker in a root restores the saved choice when the root mounts. To restore it before the first paint, keep a picker in the static part of the page or in the [fallback](#publish-a-browser-bundle).
- For `LiveTabs`, automatic activation applies by default; `ContentTabs.Activation.MANUAL` moves focus with arrows, Home, and End, and requests selection on Enter or Space. A bound selection must name an enabled tab (or `Optional.empty()` when none are enabled); update the binding in the same render that removes a selected tab or the candidate is rejected with `tab-selection`.
- For bound `LiveDialog`, update bound state to `false` in `onDismiss` to accept dismissal, or leave it `true` to keep the dialog open. The adapter invalidates the root after each callback.

## Preserve identity across updates

Call `key(String)` on elements, components, scopes, or `Elements.fragment(...)` children whose sibling positions change:

```java
var entries = div();
for (var item : items) {
  entries.child(
      fragment(
              Field.of(item.label(), Forms.input(item.id(), InputType.TEXT)),
              Button.of("Choose " + item.label()).onClick(() -> choose(item)))
          .key(item.id()));
}
```

Keyed children retain their DOM nodes, focus, and form state across insertions, removals, and reorders; changing the tag or component type replaces the node. Unkeyed children match the earliest unmatched prior sibling of the same kind (tag, text, or component type), so optional siblings such as a field hint or error message do not reset an adjacent input. Scope ID and duplicate-key rules follow [Key list items that move](components.md#key-list-items-that-move).

## Run effects

Capture `context.root()` during expansion. Keep `LiveContext` local to that expansion. Start requests, timers and subscriptions in `Live.effect` or an event handler. During expansion, scheduling work, registering cleanup, changing storage or resolving a DOM reference through browser services rejects the candidate. A rejected candidate starts zero effects.

Use the effect’s own `BrowserServices` for every operation that belongs to its lifetime.

```java
var ticker =
    Live.effect(
        "ticker-" + intervalMillis,
        services -> {
          services.interval(Duration.ofMillis(intervalMillis), () -> ticks++);
          services.onDispose(() -> log("ticker stopped"));
        });
```

- An effect starts after its render commits and stays alive as long as subsequent renders place the same key in the same parent. Encode effect dependencies in its key.
- When startup throws, Tessera immediately runs the registered cleanups and cancels pending work. Change the key or remove and remount the effect for an explicit retry.
- Effect keys share the sibling key namespace with keyed children, so collisions report `duplicate-key`.
- Removing the effect, changing its key, or closing the root runs its `onDispose` cleanups (newest first) and cancels the timers and requests started through its `BrowserServices`; on a key change, the old effect is disposed before the new one starts.
- Use `root.services()` for work and cleanups that last until the root closes. It offers the same services as an effect's `BrowserServices`.

### Share a service with event handlers

An `Effect.resource` holds a value that belongs to an effect and gives event handlers access to it. Keep one on each view and place it with `Live.effect`:

```java
private final Effect.Resource<BrowserServices.Latest> requests =
    Effect.resource(BrowserServices::latest);

Content view() {
  return fragment(
      Button.of("Retry").onClick(() -> load(requests.get())),
      Live.effect("requests", requests));
}
```

Calling `get()` before the effect starts or after it is disposed throws. Register cleanup with the services that the factory receives.

### Replace work while the view stays open

Create one `services.latest()` per independent operation in a committed effect or event handler. Keep it for the owner's lifetime. Start the replacement in the gesture, using its services for requests **and** follow-up timers.

```java
// feedback belongs to this editor. Run on a copy gesture.
feedback.replace(copy -> copy.copyText(
    draft,
    () -> {
      message = "Copied";
      copy.timeout(Duration.ofSeconds(4), () -> message = "");
    },
    reason -> message = "Select and copy the text manually"));
```

Call `feedback.cancel()` on edit. Replacement or cancellation retires the prior callbacks immediately and aborts cancellable operations. A clipboard write may still reach the OS. Its late completion and timers can no longer change this editor. Closing the owner retires its work, including cleanup registered before a failed start.

## Follow browser preferences

Use the same `dev.nthings.tessera.css.Media` value for CSS and Java. Read the initial value after
mount, then subscribe once in an effect. Registration produces no initial callback. Each change
delivers the new match and requests a render.

```java
Live.effect("motion", services -> {
  motionSafe = services.matchesMedia(Media.MOTION_SAFE);
  root.invalidate();
  services.onMediaChange(Media.MOTION_SAFE, safe -> {
    motionSafe = safe;
    if (!safe && pending != null) {
      pending.cancel();
      pending = null;
      advance();
    }
  });
});
```

For a timed slide preview, advance immediately when motion is reduced. Otherwise keep a single
pending `Cancellable` from `services.timeout` and clear it when the delay expires. The listener
above ends an outstanding wait as soon as the preference changes. See
[PreferencePanel](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/PreferencePanel.java)
on the lifecycle page.

Use `Media.FORCED_COLORS` for a browser-enforced palette. Both calls also accept direct queries
such as `"(prefers-color-scheme: dark)"` without an `@media` prefix. That query describes the
system preference. An application can still choose a light theme. See
[Preferences](../examples/live/example/Preferences.java) or run `tessera examples show preferences`.

Call `cancel()` on the subscription to stop listening early. Changing an effect key or removing
the effect stops its listeners. Listeners registered through `root.services()` last until the
root closes unless cancelled first.

## Complete a motion once

Bind `Events.ANIMATIONEND` and `Events.ANIMATIONCANCEL` for an `AnimationEvent`, or
`Events.TRANSITIONEND` and `Events.TRANSITIONCANCEL` for a `TransitionEvent`. Both extend
`MotionEvent` in `dev.nthings.tessera.browser.event`. They dispatch synchronously like clicks and
expose `elapsedSeconds()`, `directTarget()` and `pseudoElement()`. A child can bubble an event.
A pseudo-element such as `::after` reports its host as the target. Filter both with
`event.matches(Keyframes.SCALE_IN)` or `event.matches(Animatable.TRANSLATE)`. For other checks,
compare `animationName()` with `frames.name()` or inspect `propertyName()`. Browsers report
longhands such as `background-color` even for a shorthand transition.

```java
final class ReviewCard {
  private final ElementRef card = ElementRef.scoped("card");
  private boolean review;
  private boolean moving;

  LiveElement view(BrowserRoot root) {
    var slide = Transition.spring(Spring.SNAPPY, Animatable.TRANSLATE);
    var offset = Translation.x(rem(review ? 2 : 0));
    return LiveElement.of(div().id(card).translate(offset).transition(slide))
        .on(Events.TRANSITIONEND, event -> {
          if (event.matches(Animatable.TRANSLATE)) checkMove(root);
        })
        .on(Events.TRANSITIONCANCEL, event -> {
          if (event.matches(Animatable.TRANSLATE)) checkMove(root);
        })
        .text(moving ? "Moving" : review ? "In review" : "In draft");
  }

  void move(BrowserRoot root, boolean toReview) {
    review = toReview;
    moving = true;
    root.services().afterRender(() -> checkMove(root));
  }

  private void checkMove(BrowserRoot root) {
    if (moving && !root.services().element(card).transitioning(Animatable.TRANSLATE)) {
      moving = false;
      root.invalidate();
    }
  }
}
```

An unchanged value or a zero-duration move without delay may produce no event. Check the committed
element once with `transitioning` or `animating` after rendering. Check again on a matching end
or cancel event, since a replacement may already be running. Clear the pending flag before
applying the result. This also guards a preference listener that finishes the action early.
Use [motion-safe styles](styling.md#coordinate-properties) so the browser stops the movement too.

Run `tessera examples show motion` for a [reward animation](../examples/live/example/Motion.java).
The [events page](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/MotionDemo.java)
also shows a reversible transition with plain opacity feedback.

## Use browser host services

Access browser APIs through `root.services()`, or the `BrowserServices` of an effect, without handling raw JavaScript objects. `services.element(ref)` gives the operations on one element, and resolves the `ElementRef` against the root's committed DOM each time you call one:

```java
final class Discard {
  final ElementRef confirm = ElementRef.scoped("confirm");
  final ElementRef draft = ElementRef.scoped("draft");
  String saved = "";
  String error = "";

  Content view(LiveContext context) {
    var services = context.root().services();
    return main(
        input(InputType.TEXT).id(draft).ariaLabel("Draft"),
        Modal.of("Discard changes?").bindDialog(confirm),
        Button.of("Discard").onClick(() -> services.element(confirm).showModal()),
        Button.of("Select draft").onClick(() -> services.element(draft).selectAll()),
        Button.of("Autosave")
            .onClick(
                () ->
                    services.fetchText(
                        "/save",
                        result -> {
                          switch (result) {
                            case FetchResult.Ok(var body) -> saved = body;
                            case FetchResult.HttpError(var status, _) -> error = "HTTP " + status;
                            case FetchResult.NetworkError(var message) -> error = message;
                          }
                        })));
  }
}
```

`BrowserServices` covers:

- See [Schedule updates](#schedule-updates) to choose a timer, frame, poll or post-commit callback.
- **Threads**: `thread(task)` runs a task that [waits](#wait-in-a-thread).
- **Requests**: A URL that starts with `/` starts at the root of the site, also when the site is [published under a path](sites.md#publish-under-a-path). `fetchText(url, onResult)` delivers a sealed `FetchResult` (`Ok`, `HttpError`, or `NetworkError`) and aborts automatically when cancelled or disposed. `fetchBytes(url, onResult)` does the same for a file that is not text, and its `Ok` holds a `byte[]`. Let the server compress the response with `Content-Encoding`, which the browser undoes: `CRC32` works in an image, but `GZIPInputStream` and the other classes that use `Inflater` or `Deflater` do not.
- **Clipboard**: Call `copyText(text, copied, failed)` from a user event handler. The write starts immediately. While the owner is active, one callback runs asynchronously and requests a render, even if clipboard access failed before the write began. Removing the effect or closing the root drops pending callbacks.
- **Fragments**: `onFragmentChange(changed)` runs on native fragment changes, including Back and Forward. Read the initial target with `fragmentTarget`.
- **Replacement**: `latest()` [replaces an operation](#replace-work-while-the-view-stays-open) and retires its callbacks.
- **Preferences**: `matchesMedia` and `onMediaChange` [follow a media query](#follow-browser-preferences).
- **Storage**: `localStorage()` and `sessionStorage()` [remember a setting](#remember-a-setting).
- **Workers**: `worker(name, receive)` [computes off the UI thread](#compute-in-a-dedicated-worker).
- **Cleanup**: `onDispose` registers a cleanup for when the owner is disposed.

The `BrowserElement` that `services.element(ref)` returns covers:

- **Focus and selection**: `focus`, `focused`, `selection`, `select`, and `selectAll`.
- **Scrolling**: `scrollIntoView` scrolls just far enough to show an element, and respects its scroll margin.
- **Dialogs and popovers**: `showModal`, `show`, `close`, `isOpen`, `showPopover`, `hidePopover`, and `togglePopover`. Closing a dialog returns focus to the element that had it.
- **Playback**: `play`, `pause`, `seek`, `muted`, and `media`.
- **Fragments**: `fragmentTarget`, `goToFragment`, and `restoreFragmentFocus`.
- **Visibility**: `pollVisible` runs only while the element is on screen.
- **Geometry and gestures**: `bounds`, `observeSize`, `svgPoint`, `capturePointer`, `releasePointer`, and [`previewNumber`, `clearPreview` and `hold`](#try-a-pointer-preview).
- **Motion**: `animating` and `transitioning` report whether [a motion is running](#complete-a-motion-once).

References resolve against the latest committed tree. Synchronous event handlers may use refs created during that render; asynchronous work (timers, requests, effects, `afterRender`) must use a ref stored in application state and passed to the component on every render (such as `Modal.bindDialog(ref)`, `Drawer.bindDialog(ref)`, or `Dropdown.bindPanel(ref)`).

## Remember a setting

Open `/lifecycle/` and choose **Open settings**. Save a panel title and a tab note.
Close the panel and reopen it. Both return. Open the URL in a fresh tab without an opener.
Only the title follows you.

[PanelSetting](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/PanelSetting.java)
uses `services.localStorage()` for the title and `services.sessionStorage()` for the note.
Both stores hold strings for the current origin. Session storage also belongs to a tab and
survives a reload. The panel keeps edits in memory if access fails.

- `store.read(key)` returns `BrowserStorage.Present(value)`, including for `""`, `Missing` for an
  absent key or `Failure` if the browser could not read the store.
- `store.write(key, value)` and `store.remove(key)` return `Success` or `Failure`. A write replaces
  the old value in one call. If quota prevents the write, the old value remains.
- Check `failure.reason()` for `DENIED`, `QUOTA` or `UNEXPECTED`. Keep defaults, serialization and
  migration in the application. Closing a root leaves its stored values intact.

Operations run synchronously.
Try `tessera examples show remember` for a complete [signature editor](../examples/live/example/Remember.java).

## Wait in a thread

Code that waits, such as a client library with queues, timers, and executors, runs in a Java thread. `BrowserServices.thread` starts one, and the page keeps responding while it waits:

```java
services.thread(() -> {
  for (var left = 3; left > 0; left--) {
    status = left + " seconds left";
    root.invalidate();
    Thread.sleep(Duration.ofSeconds(1));
  }
  status = "Done";
});
```

The root renders when the task ends, and `root.invalidate()` renders before that. Cancelling the returned `Cancellable`, or disposing the owner of the `BrowserServices`, interrupts the thread.

Threads that the task or a library starts work too: `Thread`, virtual threads, `ReentrantLock`, `BlockingQueue`, `CountDownLatch`, `CompletableFuture`, and the executors of `java.util.concurrent`, including scheduled ones. They differ from threads of a JVM:

- **They take turns.** One thread runs until it waits or ends, so threads help with waiting, not with computing. A long computation still blocks the page.
- **The page's own thread cannot wait.** It runs event handlers and renders the root. A lock that is taken, an empty queue, or a `Future.get()` there throws an `IllegalStateException`. Start a thread in the handler instead.
- **`Thread.sleep(long)` returns at once.** GraalVM Web Image compiles it to nothing. Use `Thread.sleep(Duration)` or `TimeUnit.sleep`.
- **`synchronized` does not lock.** Threads only change where one waits, so a block without a wait inside needs no lock. Use a `ReentrantLock` when the block waits. `Object.wait()` is not available.
- **`Thread.isAlive()` is true only for the current thread.** Use `getState()` or `join`.

## Compute in a dedicated worker

Use a worker for CPU-bound work while the page keeps accepting input. The [published entry](documents.md#dedicated-module-workers) is a JavaScript module that can load Wasm. Java code on the page sends data to the module. Application objects and closures stay on the page.

The packaged [worker](../examples/static/example/Workers.java) and [Java client](../examples/live/example/WorkerClient.java) show a single calculation. The client sends bytes and receives a text total.

Map the view in your Web Image entry point.

```java
BrowserEntry.start(args, Map.of("total", host -> new WorkerClient().mount(host)));
```

Publish the same module on the page that mounts this view. The static example's page script is a separate JavaScript client, so the Java version needs only the worker declaration and mount.

```java
DocumentComponent calculation = context -> {
  context.contributeWorker(Workers.SUM);
  return Documents.wasmMount("total", "total", image, p("Computing…"));
};
```

Declare the worker in a document component with `context.contributeWorker(ScriptModule.fromResource("latency", PublishedWeb.class, "latency.js"))`. The [sampler](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/WorkerDemo.java) starts a fresh job on each request. Its [worker](../tessera-browser-showcase/src/main/resources/dev/nthings/tessera/browser/example/latency.js) takes a mode and a byte array of observations. It reports progress as text and sends the bounds as two bytes.

```java
Live.effect("sample-" + revision, owner -> {
  var job = owner.worker("latency", event -> {
    switch (event) {
      case WorkerEvent.Text(String text) -> progress = text;
      case WorkerEvent.Bytes(byte[] bounds) ->
          interval = (bounds[0] & 255) + "–" + (bounds[1] & 255) + " ms";
      case WorkerEvent.Failure(var stage, String reason) -> progress = stage + " " + reason;
    }
  });
  job.send("continuous");
  job.send(sample);
})
```

Start the worker in an effect for a job that belongs to the current view. Change the key to replace it or remove the effect to cancel. Use `root.services().worker` if the whole root owns it. Calling `job.cancel()` more than once is safe. After cancellation, queued sends are dropped and late replies cannot update the view.

- Send text or a `byte[]` immediately. Delivery starts after module evaluation and preserves send order. Startup holds up to 64 messages and 4 MiB of data, counting two bytes per UTF-16 code unit. A send beyond either limit or after shutdown throws `IllegalStateException`.
- The bridge copies the Java array and transfers its own `ArrayBuffer`. You can reuse the Java array immediately. Send a string, an `ArrayBuffer` or a typed view back. A binary reply gives Java its own copy of just the view's bytes.
- Each event requests a render. A `Failure` stops the worker. Its stage distinguishes loading and initialization (`STARTUP`), an uncaught worker error (`RUNTIME`) and an unsupported or unreadable message (`DECODE`). The application owns message formats, request identifiers, deadlines and retries.

Try `/workers/` in the showcase. Choose **Keep refining**, then edit the measurements while the count advances. The histogram follows the draft. The worker continues to use its copy of the previous input. Choose **Estimate** to replace that run with a single batch. **Cancel** removes the effect, and **Reset sampler** closes the root and mounts a fresh sampler.

### Partition a calculation across Java workers

Publish one self-contained worker entry with `context.contributeWorker(GraalWebImage.read(path).worker())`.
Each copy starts its own Java heap. In the worker's main method, install a calculation with
`NumericWorkers.serve`. Tessera runs it on a virtual thread in that worker. Keep any evolving
model in the worker between requests.

```java
NumericWorkers.serve(job -> {
  double rate = job.input().column("rates").get(job.index());
  double total = job.input().value("principal");
  var balances = job.output().doubles("balances").reserve(job.steps());
  for (int year = 0; year < job.steps(); year++) {
    total *= 1 + rate;
    balances.add(total);
  }
});
```

In the owning effect, choose the partition count. A submission consumes its input. All
partitions receive a copy of the same input and the same step count. Each has its own
zero-based index. Use zero steps for initialization or a calculation without iteration.

```java
var group = owner.numericWorkers("rates", 2, failure -> status = failure.message());
var terms = new NumericFrame().put("principal", 1000);
terms.doubles("rates").addAll(.02, .05);
group.submit(10, terms, results -> {
  difference = results.get(1).column("balances").get(9)
      - results.get(0).column("balances").get(9);
  root.invalidate();
});
```

- A group accepts one batch at a time, even during startup. Wait for `group.available()` before
  submitting again. Completion runs once with results in partition order. Use `root.invalidate()`
  for a component update or a preview frame to paint directly.
- Use `floats(name)` for single precision and `doubles(name)` for double precision. A column can
  contain interleaved values. `put(name, value)` writes one double. Each name occurs once.
- Typed arrays move from the worker to the page. Read them inside the callback. Copy readings
  you need later. The next request returns the buffers to the same worker for reuse. Appending
  Java values stages the exact floating-point bits in bounded blocks. A read or submission
  flushes pending writes to the typed array. Use `addAll(values)` for an existing array and
  `reserve(count)` followed by `add(value)` in a loop when computing values one at a time.
- Startup, execution and reply errors stop all partitions and request a render after the failure
  handler. Removing the effect or cancelling the group terminates the workers without a callback.

To connect partitioned work to a fixed-step model, bind the group and clock to the same effect.

```java
var simulation = owner.element(surface).simulate(
    SimulationClock.fixedStep(100), group,
    batch -> new NumericFrame().put("rate", rate),
    (batch, frames) -> model.accept(batch.tick(), frames),
    elapsed -> draw());
```

The zero-step request initializes each worker. On reset or seek, the simulation discards any
outstanding result and requests fresh initial state. Calculation time during preparation adds
no extra model steps. The draw callback can still run between normal batches for camera motion.

Try the [savings calculator](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/SavingsDemo.java)
at `/savings/` and its [calculation](../tessera-browser-showcase/src/main/java/dev/nthings/tessera/browser/example/CompoundInterest.java).

## Animate values without new rules

Ordinary CSS declarations generate one content-addressed rule per distinct value. For values that change frequently across renders, wrap them in `live(...)`:

```java
div()
    .blockSize(px(4))
    .live(style -> style.inlineSize(px(progress)));
```

In a browser root, `live(...)` keeps one stable CSS rule and updates an element-local custom property through CSSOM, staying compatible with `style-src 'self'`. Static pages compile `live(...)` like ordinary declarations.

See [Browser runtime internals](browser-internals.md) for commit phases, reconciliation matching, failure containment, and embedded styles.

## Rebuild one Web Image

Run `dev.nthings.tessera.webimage.WebImageBuild` in a Java process on the application runtime class path during Maven packaging. Pass the entry properties file, compiled application directory and output directory. The [showcase POM](../tessera-browser-showcase/pom.xml) runs this step before publication. Keep source-tracked output in its own directory and pass `-Dtessera.sources=true` to the process for that profile.

```properties
search.main=example.search.Main
search.include={example/search/**,example/shared/**,search-data/**}
timeline.main=example.timeline.Main
timeline.include=example/{timeline,shared}/**
```

Each include glob matches files relative to the application directory using Java path glob syntax. An optional `.exclude` glob removes files such as the publication entry. Include nested classes, shared helpers, resources and any native-image metadata. Only selected files enter the isolated application class path. Page-only styles and assets can stay outside the selection. Every runtime dependency participates in the fingerprint. Omit `.include` for an entry whose inputs cannot be isolated. It rebuilds on every invocation.

Read the result with `GraalWebImage.read(output.resolve("search.twi"))`. The archive stem names the entry. Use a consistent name across builds and a distinct name for each application. Each file holds one verified launcher and image, replaced together after successful compilation. Fresh builds compare the selected files, ordered dependencies, toolchain and source profile. A missing or damaged file rebuilds its entry. The builder prints its decision for each entry.
