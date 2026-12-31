package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Element;

/// Component that produces live content: event handlers, controlled form properties or effects. It
/// receives a [LiveContext] and can be placed only in a browser root, including as the root's view
/// itself. Portable components placed inside it still receive only a portable context.
@FunctionalInterface
public interface LiveComponent extends Content {

  /// Builds the component's content for one render. Don't keep `context` after the call returns.
  Content expand(LiveContext context);

  @Override
  default Element intoElement() {
    return LiveTree.component(getClass(), this::expand).intoElement();
  }
}
