package dev.nthings.tessera.document.components;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.internal.document.DocumentTree;

/// Base of built-in document components. Placing one wraps its [#expand(DocumentContext)] in a
/// named document component placement, so `expand` stays off the public component types.
/// Diagnostics name it by its simple class name.
abstract class BuiltinDocumentComponent implements Content {

  /// Builds the component's document content; called by the compiler for each placement.
  abstract Content expand(DocumentContext context);

  @Override
  public final Element intoElement() {
    return DocumentTree.component(getClass(), this::expand).intoElement();
  }
}
