package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Element;

/// Package-private base for built-in adaptive widgets so `expand` stays off their public API.
abstract class BuiltinLiveComponent implements Content {

  abstract Content expand(LiveContext context);

  /// The widget that this one adapts, which works on a page by itself.
  abstract Content still();

  @Override
  public final Element intoElement() {
    return LiveTree.component(getClass(), this::expand, this::still).intoElement();
  }
}
