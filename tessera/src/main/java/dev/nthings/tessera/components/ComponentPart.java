package dev.nthings.tessera.components;

import dev.nthings.tessera.css.State;

/// A styling target published by component `C`. Use its constants, such as [CodeBlock#LINE], with
/// [ComponentStyle#part]. The component owns the selector and may change its markup.
public sealed class ComponentPart<C> {
  private final String selector;

  ComponentPart(String selector) {
    this.selector = selector;
  }

  String selector() {
    return selector;
  }

  Child<C> child(String selector) {
    return new Child<>(this, " > " + selector);
  }

  /// A part whose immediate parent is also a component part.
  public static final class Child<C> extends ComponentPart<C> {
    private final ComponentPart<C> parent;
    private final String suffix;

    private Child(ComponentPart<C> parent, String suffix) {
      super(parent.selector() + suffix);
      this.parent = parent;
      this.suffix = suffix;
    }

    /// Targets this child while its parent matches any supplied state. For example,
    /// `ContentTabs.ICON.whenParent(State.SELECTED)` tracks the selected tab's icon.
    public ComponentPart<C> whenParent(State first, State... others) {
      return new ComponentPart<>(parent.selector() + State.selector(first, others) + suffix);
    }
  }
}
