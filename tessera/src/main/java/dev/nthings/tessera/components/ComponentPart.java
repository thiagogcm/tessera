package dev.nthings.tessera.components;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.StyleBlock;
import java.util.Objects;

/// A styling target published by component `C`. Use its constants, such as [CodeBlock#LINE], with
/// [ComponentStyle#part]. The component owns the selector and may change its markup.
public sealed class ComponentPart<C> {
  private final String selector;

  /// Publishes a styling target for `owner`. Declare it once as a constant on the component. The
  /// selector follows [dev.nthings.tessera.css.ScopeStyle#select]: it is trusted CSS relative to
  /// this scope. Never interpolate user input.
  ///
  /// ```java
  /// public static final ComponentPart<Notice> TITLE = ComponentPart.of(Notice.class, ":scope > h2");
  /// ```
  @CheckReturnValue
  public static <C> ComponentPart<C> of(Class<C> owner, String selector) {
    Objects.requireNonNull(owner);
    if (selector.isBlank()) {
      throw new IllegalArgumentException("A component part needs a selector");
    }
    return new ComponentPart<>(selector);
  }

  ComponentPart(String selector) {
    this.selector = selector;
  }

  /// Turns a declaration preset into a reusable block for the component that owns this part. For
  /// example, `var bold = ContentTabs.TAB.styles(t -> t.fontWeight(700));` works in
  /// `scopeStyles(bold)`, a component recipe or a query. The preset runs when the block is applied.
  @CheckReturnValue
  public ComponentStyle.Block<C> styles(StyleBlock preset) {
    Objects.requireNonNull(preset);
    return scope -> scope.part(this, preset);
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
