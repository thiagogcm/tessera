package dev.nthings.tessera.document;

import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.TagHost;
import dev.nthings.tessera.foundation.FluentBuilder;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.document.DocumentAccess;
import dev.nthings.tessera.internal.document.DocumentPayload;
import dev.nthings.tessera.internal.document.DocumentTree;
import dev.nthings.tessera.internal.engine.Placement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

/// A portable host element whose children continue with document content. The host keeps its own
/// attributes, styles and children; children added here follow them. Use it to place document
/// content, such as a footnote or late content, inside markup:
///
/// ```java
/// DocumentElement.of(p().text("Supported in current engines"))
///     .child(Footnote.of("Chromium and Firefox.").reference());
/// ```
public final class DocumentElement implements DocumentContent, FluentBuilder<DocumentElement> {

  static {
    DocumentAccess.registerHost(
        element -> new Placement.Host<>(element.host, element.children, null));
  }

  private final TagElement host;
  private final List<Placement<DocumentContext, DocumentPayload>> children = new ArrayList<>();

  private DocumentElement(TagElement host) {
    this.host = host;
  }

  /// Captures the current host and child list via [TagHost#toTagElement()]. Children added here
  /// follow those existing child objects. Late content still runs during page expansion.
  public static DocumentElement of(TagHost host) {
    return new DocumentElement(host.toTagElement());
  }

  /// Captures `host` and appends `children` after its existing children, in order. Equivalent to
  /// `of(host).children(children)`. A void host rejects any supplied child.
  public static DocumentElement of(TagHost host, DocumentContent... children) {
    return of(host).children(children);
  }

  @Override
  public DocumentElement self() {
    return this;
  }

  @Override
  public DocumentContent key(String key) {
    return DocumentTree.of(this).key(key);
  }

  /// Adds `child` as the next child. Throws IllegalStateException for a void host.
  public DocumentElement child(DocumentContent child) {
    return append(DocumentTree.capture(child));
  }

  /// Adds a text child, escaped on output.
  public DocumentElement text(String text) {
    return child(Elements.text(text));
  }

  /// Adds each child in order.
  public DocumentElement children(DocumentContent... children) {
    for (var child : children) {
      append(DocumentTree.capture(child));
    }
    return this;
  }

  /// Adds each child in iteration order.
  public DocumentElement children(Collection<? extends DocumentContent> children) {
    for (var child : children) {
      append(DocumentTree.capture(child));
    }
    return this;
  }

  /// Adds each child from `stream` in order. The stream is consumed.
  public DocumentElement children(Stream<? extends DocumentContent> stream) {
    stream.sequential().forEachOrdered(this::child);
    return this;
  }

  private DocumentElement append(Placement<DocumentContext, DocumentPayload> child) {
    AuthoringAccess.get().tag(host).requireChildren();
    children.add(child);
    return this;
  }
}
