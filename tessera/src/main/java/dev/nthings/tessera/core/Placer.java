package dev.nthings.tessera.core;

/// Places content of the family `C`, such as live or document content, inside a portable layout.
/// The `compose` factory of each family supplies one to the callback that builds the layout.
@FunctionalInterface
public interface Placer<C> {

  /// Marks the place where `content` appears and returns it as portable content, so any portable
  /// component accepts it. The content expands there, in that place's id scope and component path.
  /// The place belongs to the composition that supplied this placer: call `place` while its
  /// callback builds the layout, and return the place as part of that layout. Anywhere else it
  /// reports `foreign-placement`.
  IntoElement place(C content);
}
