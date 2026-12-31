package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.Elements;

/// Component that produces live content: event handlers, controlled form properties or effects. It
/// receives a [LiveContext] and can be placed only in a browser root, including as the root's view
/// itself. Portable components placed inside it still receive only a portable context.
@FunctionalInterface
public interface LiveComponent extends Content {

  /// Builds the component's content for one render. Don't keep `context` after the call returns.
  Content expand(LiveContext context);

  /// What a page shows in place of this component until its browser root starts. Nothing by
  /// default.
  default Content still() {
    return Elements.empty();
  }

  @Override
  default Element intoElement() {
    return LiveTree.component(getClass(), this::expand, this::still).intoElement();
  }
}
