package dev.nthings.tessera.components;

import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.ScopeStyle;

/// A portable component builder with its own id namespace, typed parts and optional default
/// presentation. Use a named final class, for example `class Metric extends
/// ScopedComponent<Metric>`, and return `this` from [#self]. For an immutable record or direct
/// control over scope naming, implement [Scope] instead.
///
/// Each placement builds a fresh host via [#buildHost]. Its scope name comes from the class name.
/// [#scopeId(String)] names an instance. [#scopeStyles] appends refinements in call order after
/// [#defaultStyles], including when [#unstyled] skips the defaults. Selectors stay within this
/// scope. Use [ComponentPart#of] to publish styling targets.
///
/// @param <C> the concrete component type, also the owner of this component's parts
public abstract class ScopedComponent<C extends ScopedComponent<C>> extends CustomizableScope<C> {
  /// Starts with default presentation enabled and an automatically assigned scope id.
  protected ScopedComponent() {}

  /// Builds the host for one placement. Keep semantics, required structure and behavior here so
  /// they survive [#unstyled]. Do not retain the context.
  protected abstract TagElement buildHost(ViewContext context);

  @Override
  final TagElement expand(ViewContext context) {
    return buildHost(context);
  }

  /// Adds optional presentation before the caller's rules. This runs on each styled expansion, so
  /// keep it free of side effects. The default adds no rules.
  protected void defaultStyles(ComponentStyle<C> styles) {}

  @Override
  final void configureTheme(ScopeStyle scope) {
    defaultStyles(new ComponentStyle<>(scope));
  }
}
