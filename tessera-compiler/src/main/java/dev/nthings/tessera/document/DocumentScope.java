package dev.nthings.tessera.document;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.ScopeDefinition;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.internal.document.DocumentTree;

/// Styled scope whose host holds document content, such as a layout around late or end-of-page
/// sections. See [ScopeDefinition] for its id, name and styles. Its host comes from the document
/// builder family, so it is always one authored element.
public interface DocumentScope extends ScopeDefinition, Content {

  /// Builds the scope's host, which carries `data-scope` and `data-scope-id`.
  TagElement expand(DocumentContext context);

  @Override
  default Element intoElement() {
    return DocumentTree.scope(this).intoElement();
  }
}
