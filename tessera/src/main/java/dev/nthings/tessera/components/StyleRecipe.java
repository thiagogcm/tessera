package dev.nthings.tessera.components;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.css.StyleBlock;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.BinaryOperator;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/// An immutable family of styles with two independent choices. Use [#element] for standalone
/// elements and [#component] for scoped components. Both choices can use site-specific enums.
/// Resolving a recipe returns a normal style block. Only the chosen rules run when the block is
/// applied.
///
/// ```java
/// enum Look { LINE, PILL }
/// var tabs = StyleRecipe.component(ContentTabs.class, Look.LINE, Size.MD,
///         s -> s.part(ContentTabs.TAB_LIST, row -> row.flex()))
///     .variant(Look.LINE, s -> s.part(ContentTabs.SELECTED_TAB, tab -> tab.underline()))
///     .variant(Look.PILL, s -> s.part(ContentTabs.SELECTED_TAB, tab -> tab.bg(Tokens.SURFACE_SUBTLE)))
///     .size(Size.SM, s -> s.part(ContentTabs.TAB, tab -> tab.p(Tokens.SPACE_1)));
/// ContentTabs.of("Mail").scopeStyles(tabs.resolve(Look.LINE, Size.SM));
/// ```
///
/// The base runs first, then the variant, size and matching combination in that order. Missing
/// entries contribute no rules. The defaults select a value for each omitted choice. Registering
/// the same choice again extends it in call order. Keep callbacks free of side effects.
@CheckReturnValue
public final class StyleRecipe<B, V extends Enum<V>, S extends Enum<S>> {
  /// What a rule applies to: one variant, one size, both, or everything when both are null.
  private record Choice<V, S>(@Nullable V variant, @Nullable S size) {}

  private final Map<Choice<V, S>, B> rules;
  private final V defaultVariant;
  private final S defaultSize;
  private final BinaryOperator<B> compose;

  private StyleRecipe(Map<Choice<V, S>, B> rules, V variant, S size, BinaryOperator<B> compose) {
    this.rules = rules;
    this.defaultVariant = Objects.requireNonNull(variant);
    this.defaultSize = Objects.requireNonNull(size);
    this.compose = compose;
  }

  /// Defines a recipe for an element's declarations. Pass its resolved blocks to `styles`.
  public static <V extends Enum<V>, S extends Enum<S>> StyleRecipe<StyleBlock, V, S> element(
      V variant, S size, StyleBlock base) {
    return new StyleRecipe<>(
        Map.of(new Choice<>(null, null), base), variant, size, StyleBlock::andThen);
  }

  /// Defines a recipe for one component type. Pass its resolved blocks to `scopeStyles`.
  public static <C, V extends Enum<V>, S extends Enum<S>>
      StyleRecipe<ComponentStyle.Block<C>, V, S> component(
          Class<C> component, V variant, S size, ComponentStyle.Block<C> base) {
    Objects.requireNonNull(component);
    return new StyleRecipe<>(
        Map.of(new Choice<>(null, null), base), variant, size, ComponentStyle.Block::andThen);
  }

  /// Derives a recipe with the same rules and different choices for [#defaults], [#forVariant] and
  /// [#forSize]. Explicit [#resolve] calls still select exactly the supplied choices.
  public StyleRecipe<B, V, S> withDefaults(V variant, S size) {
    return new StyleRecipe<>(rules, variant, size, compose);
  }

  /// Extends the shared base in call order, before any variant, size or combination rules. For a
  /// final override, apply a block after the resolved recipe on the instance instead.
  public StyleRecipe<B, V, S> base(B rules) {
    return extend(new Choice<>(null, null), rules);
  }

  /// Extends one variant at every size.
  public StyleRecipe<B, V, S> variant(V variant, B rules) {
    return extend(new Choice<>(Objects.requireNonNull(variant), null), rules);
  }

  /// Extends one size for every variant.
  public StyleRecipe<B, V, S> size(S size, B rules) {
    return extend(new Choice<>(null, Objects.requireNonNull(size)), rules);
  }

  /// Adds rules that apply only when both choices match.
  public StyleRecipe<B, V, S> combination(V variant, S size, B rules) {
    return extend(
        new Choice<>(Objects.requireNonNull(variant), Objects.requireNonNull(size)), rules);
  }

  private StyleRecipe<B, V, S> extend(Choice<V, S> choice, B added) {
    var copy = new HashMap<>(rules);
    copy.merge(choice, added, compose);
    return new StyleRecipe<>(Map.copyOf(copy), defaultVariant, defaultSize, compose);
  }

  /// Uses both defaults.
  public B defaults() {
    return resolve(defaultVariant, defaultSize);
  }

  /// Uses the default size.
  public B forVariant(V variant) {
    return resolve(variant, defaultSize);
  }

  /// Uses the default variant.
  public B forSize(S size) {
    return resolve(defaultVariant, size);
  }

  /// Combines the matching rules. No CSS or markup is emitted until the block is applied.
  public B resolve(V variant, S size) {
    Objects.requireNonNull(variant);
    Objects.requireNonNull(size);
    return Stream.of(
            new Choice<V, S>(null, null),
            new Choice<V, S>(variant, null),
            new Choice<V, S>(null, size),
            new Choice<V, S>(variant, size))
        .flatMap(choice -> Stream.ofNullable(rules.get(choice)))
        .reduce(compose)
        .orElseThrow();
  }
}
