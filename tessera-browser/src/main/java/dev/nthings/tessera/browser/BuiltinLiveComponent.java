package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Element;

/// Package-private base for built-in adaptive widgets so `expand` stays off their public API.
abstract class BuiltinLiveComponent implements Content {

  abstract Content expand(LiveContext context);

  @Override
  public final Element intoElement() {
    return LiveTree.component(getClass(), this::expand).intoElement();
  }
}
