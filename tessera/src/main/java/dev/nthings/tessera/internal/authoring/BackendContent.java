package dev.nthings.tessera.internal.authoring;

import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Element;

/// Content that one backend lowers. The shared tree carries it without looking inside, and each
/// backend recognizes its own implementation.
public interface BackendContent extends Content {

  /// What the content is, as a diagnostic names it: a component's class or a builder's name.
  String describe();

  @Override
  default Element intoElement() {
    return AuthoringAccess.get().place(new PortableNode.BackendPlacement(this));
  }
}
