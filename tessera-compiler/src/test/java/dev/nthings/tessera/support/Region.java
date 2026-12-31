package dev.nthings.tessera.support;

import static dev.nthings.tessera.core.Elements.div;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentScope;

/// An author's document scope around `content`, named `region[scopeId]` in component paths.
public record Region(String scopeId, Content content) implements DocumentScope {
  @Override
  public String scopeName() {
    return "region";
  }

  @Override
  public TagElement expand(DocumentContext context) {
    return div().child(content);
  }
}
