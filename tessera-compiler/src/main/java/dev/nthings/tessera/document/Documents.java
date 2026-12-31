package dev.nthings.tessera.document;

import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Placer;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.internal.authoring.Composition;
import dev.nthings.tessera.internal.document.DocumentPayload;
import dev.nthings.tessera.internal.document.DocumentTree;
import dev.nthings.tessera.internal.document.MountAttributes;
import dev.nthings.tessera.internal.engine.Placement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

/// Static factories for content that only a static document places. Build markup with `Elements`
/// and wrap it in [DocumentElement] when it holds document children.
public final class Documents {

  private Documents() {}

  private static DocumentContent place(Placement<DocumentContext, DocumentPayload> node) {
    return new DocumentTree(node);
  }

  /// Creates a node for pre-sanitized HTML or inline SVG, emitted verbatim without escaping,
  /// parsing or validation. Ids, links and ARIA inside it are not checked by `duplicate-id`,
  /// `missing-fragment`, site link validation or the accessibility rules, so never pass
  /// user-controlled text. Browser roots do not accept raw HTML.
  public static DocumentContent rawHtml(String trustedHtml) {
    return place(
        new DocumentTree.Leaf(new DocumentPayload.Html(trustedHtml), !trustedHtml.isBlank()));
  }

  /// Creates a `<script>` element of `type`, such as `module` or `speculationrules`, whose body is
  /// the trusted `source`. Scripts belong to document assembly: portable elements cannot be script
  /// elements. A literal `</script` in `source` is escaped so it cannot close the element; nothing
  /// else is validated, so never pass user-controlled text. Throws IllegalArgumentException if
  /// `type` is blank.
  public static DocumentContent script(String type, String source) {
    if (type.isBlank()) {
      throw new IllegalArgumentException("A script type must not be blank");
    }
    return place(new DocumentTree.Leaf(new DocumentPayload.Script(type, source), false));
  }

  /// Moves `child` to the end of `<body>` at priority 0, for content that cannot sit in its
  /// parent's content model, such as a dialog or popover inside a parent that does not allow it.
  /// The child keeps its id scope and DOM ids.
  public static DocumentContent deferred(DocumentContent child) {
    return deferred(child, 0);
  }

  /// Moves `child` to the end of `<body>` with `priority`. Lower priorities are placed first, and
  /// equal priorities keep placement order. The child keeps its id scope and DOM ids.
  public static DocumentContent deferred(DocumentContent child, int priority) {
    return place(new DocumentTree.Deferred(DocumentTree.capture(child), priority));
  }

  /// Creates content resolved after the rest of the page body is expanded, in the context where it
  /// appears. Use it to read what other elements register, such as [DocumentContext#headings()].
  /// Late content resolves first in, first out, before document-end sections and head
  /// contributions. Inside a document-end section it resolves after the other sections are
  /// expanded.
  public static DocumentContent late(Function<DocumentContext, ? extends DocumentContent> content) {
    return place(new DocumentTree.Late(content));
  }

  /// A start button for a [WasmActivation#PRESS] fallback. Give it a label describing what it
  /// starts. Place as many as needed among ordinary controls. Each stays disabled until the
  /// bootstrap can respond. Use [TagElement#child] for a richer label.
  public static TagElement wasmStart(String label) {
    return Elements.button(label).boolAttr("disabled").attr(MountAttributes.START, "");
  }

  /// Declares a host for `view` from an already built `bundle`. The compiler validates and
  /// publishes the fallback as document content, with generated and
  /// [dev.nthings.tessera.core.ElementRef#scoped] ids prefixed by the host id as the live root
  /// prefixes its own, so the first live render can hand focus and the reading position over to the
  /// elements with the same ids. The host id is a page-wide DOM id and cannot contain `=` (the
  /// host/view separator) or a null character. A view must be nonblank and contain no null
  /// character.
  public static DocumentContent wasmMount(
      String id, String view, WasmBundle bundle, DocumentContent fallback) {
    return wasmMount(id, view, bundle, WasmActivation.LOAD, fallback);
  }

  /// As [#wasmMount(String, String, WasmBundle, DocumentContent)], starting at `activation`. Hosts
  /// of one bundle start together, at the first activation among them. A [WasmActivation#PRESS]
  /// fallback requires at least one [#wasmStart] button.
  ///
  /// While the application loads, its host carries `data-tessera-loading`, and
  /// [WasmBundle#PROGRESS] tells the fallback how much of the image has arrived.
  public static DocumentContent wasmMount(
      String id,
      String view,
      WasmBundle bundle,
      WasmActivation activation,
      DocumentContent fallback) {
    if (id.indexOf('=') >= 0 || id.indexOf(0) >= 0) {
      throw new IllegalArgumentException("Invalid Wasm mount host id: " + id);
    }
    if (view.isBlank() || view.indexOf(0) >= 0) {
      throw new IllegalArgumentException("A Wasm mount needs a nonblank view name");
    }
    return place(
        new DocumentTree.Mount(id, view, bundle, activation, DocumentTree.capture(fallback)));
  }

  /// Places document content inside portable components, which accept only portable children: a
  /// footnote reference in a `Callout`, or trusted HTML in a `Card`. `layout` builds the portable
  /// content once, now, and receives the placer that turns each document value into a portable
  /// child.
  ///
  /// ```java
  /// Documents.compose(at -> Card.of("Notice").body(at.place(Documents.rawHtml(trustedHtml))));
  /// ```
  public static DocumentContent compose(
      Function<Placer<DocumentContent>, ? extends IntoElement> layout) {
    return place(new Placement.Composed<>(Composition.of(layout, DocumentTree::capture)));
  }

  /// Groups document `children` as siblings without wrapper markup.
  public static DocumentContent fragment(DocumentContent... children) {
    return fragment(List.of(children));
  }

  /// Groups document `children` as siblings without wrapper markup, in iteration order.
  public static DocumentContent fragment(Collection<? extends DocumentContent> children) {
    var nodes = new ArrayList<Placement<DocumentContext, DocumentPayload>>(children.size());
    for (var child : children) {
      nodes.add(DocumentTree.capture(child));
    }
    return place(new Placement.Fragment<>(nodes));
  }

  /// Groups document children from `stream` as siblings without wrapper markup. The stream is
  /// consumed.
  public static DocumentContent fragment(Stream<? extends DocumentContent> stream) {
    return fragment(stream.toList());
  }
}
