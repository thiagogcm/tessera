package dev.nthings.tessera.components;

import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.ScopeBlock;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.foundation.FluentBuilder;
import dev.nthings.tessera.internal.authoring.ClassNames;
import dev.nthings.tessera.internal.authoring.SharedStyles;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/// Base of the built-in components with an id scope. Placing one wraps it in a private [Scope] that
/// delegates to the package-private protocol methods below, so `expand` and `configureScope` stay
/// off the public component types. The scope is named after the component's class.
///
/// @param <B> the concrete component type, returned by the setters for chaining
abstract class BuiltinScope<B extends BuiltinScope<B>> implements IntoElement, FluentBuilder<B> {

  private final List<ComponentStyle.Block<B>> refinements = new ArrayList<>(0);

  private final @Nullable ScopeBlock shared;

  /// Instance id set through [#scopeId(String)]; `null` lets the compiler assign `<scopeName>-<n>`.
  private @Nullable String id;

  /// A component whose [#configureScope(ScopeStyle)] can read the instance.
  BuiltinScope() {
    this.shared = null;
  }

  /// A component whose placements all have the styles that `shared` writes. Pass a static method,
  /// so that it cannot read the instance: a page runs it once for all placements without
  /// refinements.
  BuiltinScope(ScopeBlock shared) {
    this.shared = shared;
  }

  /// Names this instance in the enclosing id scope; ids bound inside it are prefixed with it, as in
  /// `<id>--name`. Without it, the compiler assigns `<scopeName>-<n>`, numbered per enclosing
  /// scope. Characters outside `[A-Za-z0-9_-]` become `-` and runs of `-` collapse to one. Give
  /// repeated instances in one scope distinct ids, or their scoped ids collide (`duplicate-id`).
  public B scopeId(String id) {
    this.id = id;
    return self();
  }

  /// Refines this instance's scoped CSS after the built-in rules. Each call extends the same
  /// [ScopeStyle] in call order. Use `root` for the host and `part` for its parts. For example,
  /// `ContentTabs.of("Tools").scopeStyles(s -> s.part(ContentTabs.PANEL, p ->
  /// p.p(Tokens.SPACE_2)))`. The callback runs on every expansion, so keep it free of side effects.
  public B scopeStyles(ComponentStyle.Block<B> styles) {
    refinements.add(java.util.Objects.requireNonNull(styles));
    return self();
  }

  private void refine(ScopeStyle scope) {
    if (!refinements.isEmpty()) {
      var style = new ComponentStyle<B>(scope);
      for (var block : refinements) {
        style.styles(block);
      }
    }
  }

  /// Adds the component's scoped styles.
  void configureScope(ScopeStyle scope) {
    if (shared != null) {
      shared.configure(scope);
    }
  }

  /// Builds the component's host element; called for each placement.
  abstract TagElement expand(ViewContext context);

  @Override
  public Element intoElement() {
    return new Scoped(this, null).intoElement();
  }

  /// Keeps the id and style refinements when a backend supplies a decorated host.
  final Scope scoped(Function<ViewContext, TagElement> host) {
    return new Scoped(this, host);
  }

  private record Scoped(BuiltinScope<?> component, @Nullable Function<ViewContext, TagElement> host)
      implements Scope, SharedStyles {

    @Override
    public @Nullable String scopeId() {
      return component.id;
    }

    @Override
    public String scopeName() {
      return ClassNames.defaultScopeName(component.getClass());
    }

    @Override
    public @Nullable Class<?> sharedStyles() {
      return component.shared != null && component.refinements.isEmpty()
          ? component.getClass()
          : null;
    }

    @Override
    public void configureScope(ScopeStyle scope) {
      component.configureScope(scope);
      component.refine(scope);
    }

    @Override
    public TagElement expand(ViewContext context) {
      return host == null ? component.expand(context) : host.apply(context);
    }
  }
}
