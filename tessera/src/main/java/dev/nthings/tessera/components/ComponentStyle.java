package dev.nthings.tessera.components;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.css.Breakpoints;
import dev.nthings.tessera.css.Condition;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.StyleBlock;
import dev.nthings.tessera.foundation.FluentBuilder;
import dev.nthings.tessera.foundation.KotlinReceiver;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Function;

/// The scoped CSS of a component of type `C`. A callback on `ContentTabs`, for example, accepts
/// [ContentTabs#TAB] and rejects [CodeBlock#LINE] at compile time.
public final class ComponentStyle<C> implements FluentBuilder<ComponentStyle<C>> {
  @Override
  public ComponentStyle<C> self() {
    return this;
  }

  /// A reusable refinement for instances of one component type.
  @FunctionalInterface
  @KotlinReceiver
  public interface Block<C> {
    /// Adds rules to this instance.
    void configure(ComponentStyle<C> style);

    /// Composes two treatments of the same component in order, for example a variant and a size.
    /// Both callbacks see the same scope. Later declarations win on the same part.
    @CheckReturnValue
    default Block<C> andThen(Block<C> next) {
      Objects.requireNonNull(next);
      return style -> {
        configure(style);
        next.configure(style);
      };
    }
  }

  private final ScopeStyle scope;

  /// Gives a component author a typed view of the scope received in `configureScope`. Apply the
  /// component's own rules first, then its caller's refinements with [#styles].
  ///
  /// ```java
  /// ComponentStyle.of(Notice.class, scope).part(TITLE, s -> s.fontWeight(600)).styles(refinements);
  /// ```
  @CheckReturnValue
  public static <C> ComponentStyle<C> of(Class<C> owner, ScopeStyle scope) {
    Objects.requireNonNull(owner);
    return new ComponentStyle<>(Objects.requireNonNull(scope));
  }

  ComponentStyle(ScopeStyle scope) {
    this.scope = scope;
  }

  /// Applies a reusable block inside this scope, including inside a responsive query.
  public ComponentStyle<C> styles(Block<C> block) {
    block.configure(this);
    return this;
  }

  /// Styles the host.
  public ComponentStyle<C> root(StyleBlock styles) {
    scope.root(styles);
    return this;
  }

  /// Styles a part of this component.
  public ComponentStyle<C> part(ComponentPart<C> part, StyleBlock styles) {
    return select(part.selector(), styles);
  }

  /// Uses a trusted CSS selector for markup without a published part.
  public ComponentStyle<C> select(String selector, StyleBlock styles) {
    scope.select(selector, styles);
    return this;
  }

  /// Appends trusted CSS rules inside this component. See [ScopeStyle#stylesheet(String)].
  public ComponentStyle<C> stylesheet(String rules) {
    scope.stylesheet(rules);
    return this;
  }

  /// Keeps the component type inside a media or container query.
  public ComponentStyle<C> on(Condition.Query query, Block<C> rules) {
    scope.on(query, nested -> rules.configure(new ComponentStyle<>(nested)));
    return this;
  }

  /// Selects a reusable block for each registered mode, from narrowest to widest. Pass a method
  /// reference such as `recipe::forSize` or a function returning a block.
  public <M extends Enum<M>> ComponentStyle<C> responsive(
      Breakpoints<M> sizes, Function<M, ? extends Block<C>> preset) {
    return responsive(sizes, (mode, view) -> view.styles(preset.apply(mode)));
  }

  /// Applies the callback once per registered mode, from narrowest to widest, when authoring CSS.
  /// Each block uses the exclusive query from [Breakpoints#only].
  public <M extends Enum<M>> ComponentStyle<C> responsive(
      Breakpoints<M> sizes, BiConsumer<M, ComponentStyle<C>> rules) {
    scope.responsive(sizes, (mode, nested) -> rules.accept(mode, new ComponentStyle<>(nested)));
    return this;
  }
}
