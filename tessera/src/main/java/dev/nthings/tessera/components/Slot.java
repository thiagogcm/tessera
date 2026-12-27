package dev.nthings.tessera.components;

import dev.nthings.tessera.core.IntoElement;

/// Supplies portable content inside a component-owned element. Each component exposes the data
/// available at that position through the type of its slot. The component keeps its host,
/// references and interactions. For example, a [ContentTabs#tabLabel] renders inside a button.
///
/// Render fresh content without side effects. A slot can run again for another placement or live
/// render. Inside a native control use non-interactive phrasing content, because the compiler
/// reports `nested-interactive` for a link or control there. Keep the visible wording consistent
/// with the control's accessible name.
@FunctionalInterface
public interface Slot<T> {
  /// Renders the supplied value at this position.
  IntoElement render(T value);
}
