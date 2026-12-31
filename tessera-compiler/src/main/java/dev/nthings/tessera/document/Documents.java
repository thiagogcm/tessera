package dev.nthings.tessera.document;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.internal.diagnostic.SourceProvenance;
import dev.nthings.tessera.internal.document.DocumentPayload;
import dev.nthings.tessera.internal.document.DocumentTree;
import dev.nthings.tessera.internal.document.MountAttributes;
import dev.nthings.tessera.internal.engine.Placement;
import java.util.function.Function;

/// Static factories for content that only a static document places. Every builder accepts them as
/// children, next to the markup of `Elements`.
public final class Documents {

  private Documents() {}

  private static Content place(Placement<DocumentContext, DocumentPayload> node) {
    return new DocumentTree(node);
  }

  /// Creates a node for pre-sanitized HTML or inline SVG, emitted without escaping, so never pass
  /// user-controlled text. Its links are checked and published like those of elements, and its ids
  /// are fragment targets. No other rule reads it, such as `duplicate-id` or the accessibility
  /// rules. Browser roots do not accept raw HTML.
  public static Content rawHtml(String trustedHtml) {
    return place(
        new DocumentTree.Leaf(
            new DocumentPayload.Html(trustedHtml),
            !trustedHtml.isBlank(),
            SourceProvenance.capture()));
  }

  /// Creates a `<script>` element of `type`, such as `module` or `speculationrules`, whose body is
  /// the trusted `source`. Scripts belong to document assembly: portable elements cannot be script
  /// elements. A literal `</script` in `source` is escaped so it cannot close the element; nothing
  /// else is validated, so never pass user-controlled text. Throws IllegalArgumentException if
  /// `type` is blank.
  public static Content script(String type, String source) {
    if (type.isBlank()) {
      throw new IllegalArgumentException("A script type must not be blank");
    }
    return place(new DocumentTree.Leaf(new DocumentPayload.Script(type, source), false, null));
  }

  /// Moves `child` to the end of `<body>` at priority 0, for content that cannot sit in its
  /// parent's content model, such as a dialog or popover inside a parent that does not allow it.
  /// The child keeps its id scope and DOM ids.
  public static Content deferred(Content child) {
    return deferred(child, 0);
  }

  /// Moves `child` to the end of `<body>` with `priority`. Lower priorities are placed first, and
  /// equal priorities keep placement order. The child keeps its id scope and DOM ids.
  public static Content deferred(Content child, int priority) {
    return place(new DocumentTree.Deferred(child.intoElement(), priority));
  }

  /// Creates content resolved after the rest of the page body is expanded, in the context where it
  /// appears. Use it to read what other elements register, such as [DocumentContext#headings()].
  /// Late content resolves first in, first out, before document-end sections and head
  /// contributions. Inside a document-end section it resolves after the other sections are
  /// expanded.
  public static Content late(Function<DocumentContext, ? extends Content> content) {
    return place(new DocumentTree.Late(content));
  }

  /// Shows `content` as it looks before its browser root starts, on a page that never starts one.
  /// Buttons with a click handler are disabled, bound controls show their value, and effects are
  /// left out. The fallback of a [#wasmMount] needs no such call.
  public static Content still(Content content) {
    return place(new DocumentTree.Still(content.intoElement()));
  }

  /// A start button for a [WasmActivation#PRESS] fallback. Give it a label describing what it
  /// starts. Place as many as needed among ordinary controls. Each stays disabled until the
  /// bootstrap can respond. Use [TagElement#child] for a richer label.
  public static TagElement wasmStart(String label) {
    return Elements.button(label).boolAttr("disabled").attr(MountAttributes.START, "");
  }

  /// Declares a host for `view` from an already built `bundle`. The compiler validates and
  /// publishes the fallback as it looks before the root starts: buttons with a click handler are
  /// disabled and bound controls show their value. It gives generated and
  /// [dev.nthings.tessera.core.ElementRef#scoped] ids the host id as a prefix, as the live root
  /// does with its own, so the first live render can hand focus and the reading position over to
  /// the elements with the same ids. The host id is a page-wide DOM id and cannot contain `=` (the
  /// host/view separator) or a null character. A view must be nonblank and contain no null
  /// character.
  public static Content wasmMount(String id, String view, WasmBundle bundle, Content fallback) {
    return wasmMount(id, view, bundle, WasmActivation.LOAD, fallback);
  }

  /// As [#wasmMount(String, String, WasmBundle, Content)], starting at `activation`. Hosts of one
  /// bundle start together, at the first activation among them. A [WasmActivation#PRESS] fallback
  /// requires at least one [#wasmStart] button.
  ///
  /// While the application loads, its host carries `data-tessera-loading`, and
  /// [WasmBundle#PROGRESS] tells the fallback how much of the image has arrived.
  public static Content wasmMount(
      String id, String view, WasmBundle bundle, WasmActivation activation, Content fallback) {
    if (id.indexOf('=') >= 0 || id.indexOf(0) >= 0) {
      throw new IllegalArgumentException("Invalid Wasm mount host id: " + id);
    }
    if (view.isBlank() || view.indexOf(0) >= 0) {
      throw new IllegalArgumentException("A Wasm mount needs a nonblank view name");
    }
    return place(new DocumentTree.Mount(id, view, bundle, activation, fallback.intoElement()));
  }
}
