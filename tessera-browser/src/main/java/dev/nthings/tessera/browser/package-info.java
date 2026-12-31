/// Experimental browser backend: mounts Tessera components in a page as Java compiled to
/// WebAssembly with GraalVM Web Image.
///
/// [BrowserRoot#mount] renders a [LiveComponent] view into a host element and re-renders it after
/// [BrowserRoot#invalidate()] or a [BrowserRoot#update(Runnable)] wrapper runs, reconciling the
/// native DOM by sibling key and kind, so focus, selection and form state survive updates. Views
/// return ordinary content. Its elements can take a click handler or a bound value, and any builder
/// can hold [LiveElement] hosts with handlers of other
/// [events][dev.nthings.tessera.browser.event.Events], [Live#effect] placements, and
/// [LiveComponent] and [LiveScope] callbacks that receive a [LiveContext]. Content that only a
/// static page can lower, such as raw HTML, is reported as `document-only-content`.
/// [BrowserServices] gives element operations (focus, dialogs, popovers, media), timers and
/// requests that end with the root or effect that owns them. [BrowserEntry] mounts the hosts a page
/// declares for one compiled entry point.
///
/// Rendering goes through `internal.live.ViewRenderer`, so a mounted view expands, links and
/// validates portable content exactly like a compiled page. Bundled widget scripts that portable
/// elements declare for documents are not loaded.
@NullMarked
package dev.nthings.tessera.browser;

import org.jspecify.annotations.NullMarked;
