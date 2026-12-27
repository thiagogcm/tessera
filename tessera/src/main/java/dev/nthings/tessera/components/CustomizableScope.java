package dev.nthings.tessera.components;

import dev.nthings.tessera.css.ScopeStyle;

/// Opt in only on components that separate required behavior from their default presentation.
abstract class CustomizableScope<B extends CustomizableScope<B>> extends BuiltinScope<B> {
  private boolean styled = true;

  /// Omits this component's default presentation. Keeps its semantic elements, interactions,
  /// structural rules and any [#scopeStyles] refinements, regardless of call order. The browser and
  /// document defaults still apply. Content supplied by the caller retains its own styles.
  public final B unstyled() {
    styled = false;
    return self();
  }

  final boolean styled() {
    return styled;
  }

  @Override
  final void configureScope(ScopeStyle scope) {
    if (styled) {
      configureTheme(scope);
    }
    configureBehavior(scope);
  }

  abstract void configureTheme(ScopeStyle scope);

  void configureBehavior(ScopeStyle scope) {}
}
