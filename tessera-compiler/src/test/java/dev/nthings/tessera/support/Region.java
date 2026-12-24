package dev.nthings.tessera.support;

import static dev.nthings.tessera.core.Elements.div;

import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.DocumentScope;

/// An author's document scope around `content`, named `region[scopeId]` in component paths.
public record Region(String scopeId, DocumentContent content) implements DocumentScope {
  @Override
  public String scopeName() {
    return "region";
  }

  @Override
  public DocumentElement expand(DocumentContext context) {
    return DocumentElement.of(div()).child(content);
  }
}
