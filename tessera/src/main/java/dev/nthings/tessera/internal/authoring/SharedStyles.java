package dev.nthings.tessera.internal.authoring;

import org.jspecify.annotations.Nullable;

/// A scope whose styles can be those of every placement of its component, so a stylesheet registers
/// them once.
public interface SharedStyles {

  /// The component whose placements all have this scope's name and styles, or null when the styles
  /// belong to this placement.
  @Nullable Class<?> sharedStyles();
}
