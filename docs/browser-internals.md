# Browser runtime internals

This guide documents the implementation contracts of the experimental `tessera-browser` runtime. See [Browser rendering](browser-rendering.md) for user-facing authoring and setup, and [Architecture](architecture.md) for shared module boundaries.

## Runtime layers

The public package `browser` holds handles and adapters. The runtime behind it is not exported:

| Package | Owns |
| --- | --- |
| `internal.mount` | `MountedRoot`, the lifecycle behind `BrowserRoot`; `Lifetime`, the ownership behind `BrowserServices`; `DomReconciler`, `SiblingPlan`, `FormControl`, and `StyleSink`; `WidgetController`, the contract of a stateful widget; and the controllers of tooltips, copy buttons, and color scheme pickers, which need no adapter |
| `internal.widget` | The controllers of `LiveDialog`, `LiveTabs`, and `LiveSearchPalette` |
| `internal.dom` | `Dom`, `WidgetDom`, and `NativeEvent`, the only code that calls JavaScript |

`LiveBehavior` picks those last controllers from the markup that a portable component declares. The controllers do what the bundled scripts do on a static page. On a page that has both, `CopyController` handles a click before the script does and marks it as handled, and `ColorSchemeController` uses the custom element that the script defined.

The runtime calls no public type of `browser`. `BrowserRoot` gives `MountedRoot` a function that renders one candidate, and `LiveElement` gives the reconciler `LiveBehavior` data: listeners, control properties, a widget binding, or an effect as a `Reaction` that receives its `Lifetime`.

## Live rendering pipeline

`ViewRenderer.render(...)` (qualified-exported from `dev.nthings.tessera.internal.live` only to `dev.nthings.tessera.browser`) lowers `Placement<C, M>` trees through shared `ViewExpansion`, `ReferenceLinker`, and `ViewValidation` before any DOM mutation occurs. `tessera-browser` implements `ViewRenderer.Backend` in `LiveBackend`. It wraps the shared `ExpansionContext` in a `LiveContext`, while portable callbacks still receive only `ViewContext`.

The browser module owns the concrete payload type `M` carrying event listeners, `ControlProperties`, widget controllers, and effect descriptors. Shared expansion carries `M` through `LinkedNode` without interpreting browser types and invokes the backend to validate live control bindings alongside shared semantic checks.

## Commit phases and root lifecycle

Each `MountedRoot` owns its committed tree and runs one commit at a time. Every native listener, widget controller, and effect belongs to the mounted node that holds it, and `DomReconciler` releases a node's resources once, either when a commit replaces the node or when the root closes.

```mermaid
sequenceDiagram
    accTitle: Browser commit phases
    accDescr: MountedRoot expands and validates a candidate, adds its style rules, patches the DOM, commits the tree with its references and IDs, retires obsolete work, hands off fallback focus and scroll on the first commit, and starts new effects only if the root remains open.
    participant Root as MountedRoot
    participant Render as ViewRenderer
    participant Reconcile as DomReconciler
    participant App as Application callbacks

    Root->>Render: Expand, link, and validate candidate
    Render-->>Root: ViewSnapshot (tree, embedded CSS, refs, IDs)
    Root->>Root: Verify introduced DOM IDs against document
    Root->>Root: Insert missing style rules
    Root->>Reconcile: Patch DOM; candidate becomes the committed tree
    Root->>Root: Commit references and owned IDs
    Root->>Reconcile: Retire replaced resources
    Reconcile->>App: Run obsolete effect cleanups (newest first)
    Root->>Reconcile: Update widgets and hand off fallback focus and scroll (first commit)
    alt close() called during the turn
        App->>Root: close()
        Root->>Reconcile: Release all owned resources when the turn ends
    else Root remains open
        Root->>App: Start newly committed effects
        Root->>App: Run queued afterRender tasks while open
    end
```

`MountedRoot` records its lifecycle in one private `Phase` enum (`OPEN`, `EXPANDING`, `COMMITTING`, `CLOSED`). A render turn first prepares a candidate (expansion, linking, and validation, leaving the DOM untouched), then commits it, retires what it replaced, and activates what it placed. `CLOSED` is terminal and idempotent: `close()` enters it before releasing anything, so callbacks that run during the release see a closed root.

```mermaid
stateDiagram-v2
    accTitle: Browser root lifecycle states
    accDescr: An open root runs render turns. Closing an open root releases every owned resource at once; closing a rendering root releases them when its turn ends.
    [*] --> Open
    Open --> Expanding: Prepare a candidate
    Expanding --> Open: Update rejected
    Expanding --> Committing: Candidate validated
    Committing --> Open: Retired and activated
    Open --> Closed: close()
    Expanding --> Closed: close() or initial rejection
    Committing --> Closed: close() or native DOM failure
    Closed --> [*]
```

No application effect cleanup runs mid-reconciliation. If a callback calls `close()` during a render turn, the root becomes `CLOSED` immediately, which drops event dispatch and scheduling and starts no further effect. The turn then ends and releases everything the root owns. A close during expansion discards the candidate.

| Phase | `invalidate()` | Event dispatch and host callbacks |
| --- | --- | --- |
| `OPEN` | Marks the root dirty and schedules a flush unless one is pending | Run |
| `EXPANDING` | Marks the root dirty | Starting browser work through services rejects the candidate |
| `COMMITTING` | Marks the root dirty | Runs callbacks triggered by the commit |
| `CLOSED` | Ignored | Dropped |

### Failure containment

Failures are surfaced as readable browser `Error` reports naming the host root rather than raw WebAssembly/Java proxy exceptions:

| Failure point | Runtime behavior |
| --- | --- |
| Validation diagnostics, `cross-root-id`, or throwing render/style callback | Initial rejection releases the host and throws from `mount`. A rejected update preserves the committed DOM and can retry on invalidation. Callback failures include component and key path. |
| `BrowserRoot.mount` given a theme that fails [theme contrast](diagnostics.md#theme-contrast) | `mount` throws `IllegalArgumentException` listing the `theme-contrast` diagnostics; inside a `BrowserEntry` mount this is reported as a failed mount and the host keeps its fallback content. |
| DOM failure during the first commit | The first commit builds off-host and then replaces the fallback in one step. The original fallback nodes stay, or return with focus on the element that had it; the root closes and reports the error, and other hosts continue mounting. |
| Unexpected native DOM failure during update of live tree | Closes the root, releases everything it owns, and reports the error without claiming arbitrary DOM rollback. |
| Event handler or effect startup failure | Reports the error and disposes any partial effect immediately. Siblings continue unless the root closes. |
| `update(change)` wrapper whose change throws | Invalidates the root anyway, so state changed before the failure renders; the failure propagates to the caller (an event handler reports it). |
| Cleanup failure during retirement or close | Continues running all remaining cleanups and reports collected failures together once. |
| Async completion after cancellation or close | Ignored; never invokes application callback or invalidates the root. A cancelled `thread` is interrupted instead, and an open root still renders once its task ends. |

## Native identity and DOM reconciliation

Linking preserves components, scopes, fragments, and keyed items as `LinkedNode.Group` nodes carrying an optional sibling key and a stable definition (`scopeName()` for scopes, `FragmentElement` for fragments, the authoring type for components, or one shared definition for other keyed content). `DomReconciler` brackets each group between two anchor comment nodes and manages the entire range between them.

For each parent, the pure `SiblingPlan` decides which previous sibling each candidate child retains, which retained siblings move, and which anchor each child is placed before (the previous sibling its nearest later retained sibling retains, or the end of the range), without touching the DOM. `DomReconciler` then applies the plan: it moves the out-of-order ranges walking backwards, so every anchor already sits in its final place, and creates new children before their anchors in document order. Seeded randomized JVM tests (`SiblingPlanTest`) check the plan against independent oracles: occurrence-order matching, a quadratic longest-increasing-subsequence search for minimal movement, and a model of the reconciler's DOM operations that must yield the candidate order without moving the children the plan keeps in place.

| Candidate node | Matching strategy |
| --- | --- |
| Keyed group | Exact sibling key and same authoring definition within the same parent |
| Unkeyed group | Earliest unmatched prior sibling group with the same authoring definition |
| Element | Earliest unmatched prior sibling element with the same tag name |
| Text | Earliest unmatched prior sibling text node |
| Mismatched node | Create replacement node or range; retire the obsolete subtree |

- **Occurrence order**: The k-th candidate child with a given identity retains the k-th previous sibling with that identity.
- **Minimal movement**: Retained sibling ranges on the longest increasing subsequence stay fixed in the DOM; only out-of-order ranges move, using state-preserving `moveBefore` when the browser supports it. New nodes insert directly at their final positions.
- **Namespace-aware creation**: Elements are created in their `TagName` namespace, keeping inline SVG nodes valid in the DOM.
- **Selective patching**: Unchanged attributes are skipped so unrelated updates never clobber dirty native input state.

## Event dispatch and form property synchronization

- **Native events**: The `NativeEvent` record implements every public event interface and holds only the dispatched JavaScript event, which it reads when an accessor is called; the `EventType` of the handler selects the interface it receives. A property the event lacks reads as its default. `KeyboardEvent.composing()` reads the native `isComposing` flag, which the built-in widget adapters also check before acting on a key.
- **Listeners**: Listener identity is `(type, capture)`. Re-rendering with unchanged `EventOption` flags swaps the Java callback behind the single native listener without re-registering; changed flags re-register, and omitted listeners detach immediately. A spent `ONCE` listener stays spent until a render omits it.
- **Portable defaults**: Shared `ControlLowerer` lowers `initialValue`, `initialChecked`, and `initialSelectedValues` identically for both backends and tags each default declaration in `ViewSnapshot`. On insertion, `DomReconciler` establishes the native reset baseline; on updates to retained controls, user edits survive. Newly added `<option>` elements still apply their declared default on arrival.
- **Live control bindings**: Each mounted input, textarea, or select has one `FormControl`, which holds its native state across a commit. It applies the `ControlProperties` (bound values, checked flags, and multi-select lists) after DOM children are patched so native radio-group updates settle first. When a render removes a binding, it captures the native state of the control before patching and restores it afterwards, so control returns to the browser seamlessly. Only actual property differences are written.
- **IME composition**: Inputs and textareas track composition state per native node. Controlled value writes defer until `compositionend`, when `FormControl` dispatches one more `input` event with the committed text and `composing() == false`. Like any edit, it requests reconciliation.

## Effects and host services

`Live.effect(key, effect)` lowers into a keyed `LinkedNode.Group` leaf holding an effect payload, anchored by a comment node. Each started effect owns one `Lifetime`, which its `BrowserServices` starts work in. Disposing a `Lifetime` runs its `onDispose` cleanups newest first, then cancels its pending work; subtrees dispose descendant first. Registering a cleanup on a disposed `Lifetime` runs it immediately.

A site can be [published under a path](sites.md#publish-under-a-path). The compiler writes it to `data-base-path` on `<html>`, and each `MountedRoot` reads it once. `DomReconciler` adds it to URL attributes, `StyleSink` to typed CSS images, and `BrowserServices` to the requests, so views keep URLs from the site root in every snapshot.

`BrowserRoot.services()` uses the `Lifetime` of the root, which is disposed after every effect when the root closes. Pending timers (`timeout`, `interval`, `frame`) and requests (`fetchText`, `fetchBytes`) own individual native cancellation handles and `AbortController` instances that release automatically upon cancellation or when the owner is disposed.

Operations on `BrowserElement`, the handle that `BrowserServices.element` returns, resolve `ElementRef` through the latest committed `ViewSnapshot.references()` map and look up the element inside the root's own host container, preventing cross-root access and never exposing raw JS objects.

Web Image converts strings between JavaScript and Java, but no typed arrays. `fetchBytes` therefore passes a body as a string with one character for each byte, which Java encodes as ISO 8859-1.

## Threads

GraalVM Web Image runs all Java code on the page's thread. It compiles `Thread.start()` to nothing and rejects `LockSupport.park()`, so executors silently never run and locks fail. `tessera-browser` supplies both with JavaScript Promise Integration, which lets the browser suspend a WebAssembly stack until a promise resolves.

- **Substitutions**: The classes of `internal.graal` that end in `Target` replace methods of `Thread`, its builders and factories, `LockSupport`, and `Executors` in the image, through the annotations of `org.graalvm.nativeimage`. On a JVM they have no effect. Everything in `java.util.concurrent` waits through `LockSupport`. The only other substitutions there are the `ConditionNode` classes, which reject the page's own thread.
- **Fibers**: A `Fiber` is the execution of one started thread. `launchStack` calls it through `WebAssembly.promising` in a task of its own, and `suspendStack` returns a promise that a timer or `unpark` resolves. The fiber sets the current thread before and after each wait, so `Thread.currentThread()`, thread locals, and lock ownership are correct.
- **Browser threads**: Web Image also compiles `getState()`, `interrupt()`, and `isInterrupted()` to constants. Builders and default factories therefore create a `BrowserThread`, which overrides them.
- **The page's own thread**: Event handlers, timers, and renders have JavaScript below them on the stack, which cannot be suspended. `Fiber` rejects their waits before the browser would. A wait for a condition, such as for an item in an empty queue, fails before it releases its lock, so other threads can still use the lock and the queue.
- **Launcher**: An import suspends only when it is wrapped in `WebAssembly.Suspending` before the image is instantiated. `GraalWebImage` adds this to the launcher for the one import that needs it, by its name. A browser without the API still runs images that start no thread.

A wait resolves through `scheduler.postTask`, so input and painting get their turn between two threads. At the pinned browser builds, a change of threads takes less than 10 microseconds in both engines.

## Checksums

The classes of `java.util.zip` load a native library, which an image does not have. `ZipUtilsTarget` skips the loading, so that a library can mention them. `CRC32Target` replaces the public methods of `CRC32` with a computation in Java, because Web Image already replaces the native ones with methods that throw. `Inflater` and `Deflater` still throw an `UnsupportedOperationException`.

## Bootstrap protocol and cross-root identity

Every page with at least one `Documents.wasmMount` receives one shared `wasm-bootstrap.js` module and host markers (`data-tessera-bundle`, `data-tessera-entry`, `data-tessera-integrity`, `data-tessera-image`, `data-tessera-image-integrity`, `data-tessera-image-size`, `data-tessera-view`, and `data-tessera-activation` unless the mount starts on load).

1. The bootstrap probes WasmGC capability, then waits for each entry's [activation](browser-rendering.md#choose-when-the-application-starts). Active entries download their WebAssembly images concurrently. In a secure context the bootstrap reads the image as it arrives, so that it can report the progress, and then checks its SHA-384 digest itself: a `fetch` with integrity metadata delivers nothing until the whole response is there. Without `crypto.subtle`, the browser checks the integrity.
2. Each attempt loads one verified launcher per entry. The bootstrap serializes launcher execution across entries. Because every GraalVM Web Image launcher assigns the global `GraalVM` object, the bootstrap captures each launcher's instance immediately after load and restores the previous global value.
3. Each entry runs with its own `Config` (carrying the verified image in `config.tesseraWasmBytes`) and receives its assigned `host=view` pairs as `main(String[] args)`.
4. The group disposes every activation listener and observer at the first trigger. A failed attempt aborts its image request and ignores later progress. Successful roots keep their hosts. A rejected first commit releases its root before the entry returns. One deliberate retry starts the remaining hosts with fresh resource checks.

Cross-root identity checks inspect the live document across all entries:

- Mounting rejects any host that already holds a root, sits inside an active root, or contains one.
- Every DOM ID introduced by a candidate (present in `ViewSnapshot.ids()` and absent from the root's previous commit) is checked against the host element and all DOM nodes outside the root's owned descendants. Any match, including the host's own reserved ID, rejects the candidate with `cross-root-id`. Each ID is first looked up in the document; the IDs whose first element lies inside the host, such as fallback content, are then checked together in one pass over every element with an ID, so fallback content cannot hide a page element that uses one.
- Already-committed IDs belong to the root until a later render stops emitting them; reintroducing a released ID checks it again.

## First-commit fallback handoff

The first commit builds off-host, so a failure restores the exact fallback nodes, including their dirty native control state. The installation then replaces the fallback in one task, without an intermediate paint, and hands the reader's context over to the committed tree. Matching uses DOM IDs because fallback and live content are separate node trees. `Documents.wasmMount` compiles the fallback in the same ID scope the live root renders in, so generated, `ElementRef.scoped` and `ElementRef.page` IDs all match when the two render the same structure; the `cross-root-id` check treats IDs inside the host as the root's own, so a candidate may reuse them.

1. While building, each created input, textarea, or select with an ID treats the fallback control with that ID as its previous instance, as a retained control keeps its browser-owned state. For each property its bindings leave to the browser, it queues what the user changed on the fallback control: a value or checked flag that differs from the fallback's default, the caret and selection when the value carries over or already matches, and a select's choice, matched to the live options by value. A bound property shows application state instead, so text typed into the fallback field of a bound value is dropped rather than bypassing that state. Controls of different kinds (tag or input type) share nothing.
2. Before replacing the fallback, `Dom.takeFallback` records the focused fallback element. When the window is scrolled past the host's top edge, it also records the ID of the first fallback element with an ID that reaches below the top of the viewport, and that element's offset from it.
3. After moving the new tree into the host, `DomReconciler.commit` restores the queued control state, then applies control bindings, exactly as for retained controls. If installation fails, the original nodes return and focus returns to the recorded element.
4. After the tree, references, and widget controllers are in place, and before effects start, `DomReconciler.handOff` scrolls the window so the committed element with the recorded anchor ID sits at the recorded offset, then focuses the committed element with the focused element's ID if focus fell back to the document. Both elements are looked up inside the host; a missing counterpart changes nothing. Focus events from the handoff reach committed handlers. Effects and `afterRender` tasks run afterwards and may move focus again.

When the host lies entirely below the top of the viewport, the replacement only changes content under the reading line. When it lies entirely above, browser scroll anchoring (`overflow-anchor`) keeps the visible content in place. Only the window is adjusted; a host inside its own scroll container keeps that container's offset as the browser clamps it.

## Embedded styles

Each root owns one constructed `CSSStyleSheet` (`StyleSink`), adopted into `document.adoptedStyleSheets` while the root lives. It requires no inline `<style>` element and operates cleanly under the full `style-src 'self'` deployment CSP.

- **Root isolation**: `StyleSheet.embeddedBaseRules(theme)` scopes reset and base rules beneath `[data-tessera-root]` and theme tokens under a content-addressed `data-tessera-theme` key (`StyleSheet.themeKey(theme)`). Mounting never styles `:root`, `body`, or surrounding host markup, and omits cross-document view transitions.
- **Keyed incremental diffing**: Each rule from `StyleSheet.embeddedRules()` carries a short key (a `u-*` class, a `data-scope` selector, or an `@property` name). `StyleSink` inserts the rules its sheet lacks before the DOM is patched. Cascade layers order the rules, so neither insertion order nor a copy in another root's sheet changes the result.
- **Bounded retention**: Unused rules stay in the sheet for later renders. Once more than **512** have collected, a commit deletes every rule it does not use. `StyleSheet.LAYER_ORDER` is the first rule of each sheet.
- **Live style values**: `TagElement.live(...)` compiles each dynamic property via `StyleSheet.registerLive` as `property: var(--tl-property)` paired with an `@property` declaration (`inherits: false`). Reconcilers update `--tl-*` via CSSOM `style.setProperty`, avoiding rule churn while keeping values in their proper cascade layer.

## Scheduling internals

`MountedRoot` schedules flushes into a macrotask queue, coalescing repeated `invalidate()` calls before the flush runs. Each flush applies up to 8 turns (`WORK_BUDGET`) before yielding to `requestAnimationFrame` so the browser can paint. If 32 consecutive turns (`RUNAWAY_LIMIT`) each invalidate the root again, scheduling halts with one browser `Error` and preserves the last committed tree until an external event or call invalidates the root.

`BrowserServices.frame` tasks of one root share a single native `requestAnimationFrame` request. When it fires, the root runs every task queued for that frame, then flushes synchronously within the same callback if any task invalidated it, cancelling the flush that invalidation scheduled. The render therefore commits before the browser paints that frame, under the same limits. A task queued while the batch runs waits for the next frame, as with native `requestAnimationFrame`.
