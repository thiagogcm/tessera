package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.ScopeDefinition;
import dev.nthings.tessera.internal.diagnostic.SourceProvenance;
import dev.nthings.tessera.internal.engine.Placement;

/// Styled scope whose host carries live behavior, such as event handlers on the scope's own
/// element. See [ScopeDefinition] for its id, name and styles. Its host comes from the live builder
/// family, so it is always one authored element.
public interface LiveScope extends ScopeDefinition, Content {

  /// Builds the scope's host, which carries `data-scope` and `data-scope-id`.
  LiveElement expand(LiveContext context);

  /// What a page shows in place of this component until its browser root starts. Nothing by
  /// default.
  default Content still() {
    return Elements.empty();
  }

  @Override
  default Element intoElement() {
    return new LiveTree(
            new Placement.OfScope<>(
                this, SourceProvenance.capture(), context -> expand(context).capture()),
            this::still)
        .intoElement();
  }
}
