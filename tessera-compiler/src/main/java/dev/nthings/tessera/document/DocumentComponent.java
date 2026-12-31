package dev.nthings.tessera.document;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.internal.document.DocumentTree;

/// Component that needs document assembly: head contributions, page scripts, late or document-end
/// content, the collected outline, or document children such as raw HTML. It receives a
/// [DocumentContext] and returns [Content], so it can be placed only in static pages. Portable
/// `Component`s placed inside it still receive only a `ViewContext`.
@FunctionalInterface
public interface DocumentComponent extends Content {

  /// Builds the component's content. Expansion calls this for each place the component appears.
  /// Don't keep `context` after the call returns.
  Content expand(DocumentContext context);

  @Override
  default Element intoElement() {
    return DocumentTree.component(getClass(), this::expand).intoElement();
  }
}
