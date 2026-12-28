package dev.nthings.tessera.components;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.css.StyleBlock;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.BinaryOperator;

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
  private record Pair<V, S>(V variant, S size) {}

  private final B base;
  private final V defaultVariant;
  private final S defaultSize;
  private final BinaryOperator<B> compose;
  private final Map<V, B> variants;
  private final Map<S, B> sizes;
  private final Map<Pair<V, S>, B> combinations;

  private StyleRecipe(
      B base,
      V variant,
      S size,
      BinaryOperator<B> compose,
      Map<V, B> variants,
      Map<S, B> sizes,
      Map<Pair<V, S>, B> combinations) {
    this.base = Objects.requireNonNull(base);
    this.defaultVariant = Objects.requireNonNull(variant);
    this.defaultSize = Objects.requireNonNull(size);
    this.compose = compose;
    this.variants = variants;
    this.sizes = sizes;
    this.combinations = combinations;
  }

  /// Defines a recipe for an element's declarations. Pass its resolved blocks to `styles`.
  public static <V extends Enum<V>, S extends Enum<S>> StyleRecipe<StyleBlock, V, S> element(
      V variant, S size, StyleBlock base) {
    return new StyleRecipe<>(
        base, variant, size, StyleBlock::andThen, Map.of(), Map.of(), Map.of());
  }

  /// Defines a recipe for one component type. Pass its resolved blocks to `scopeStyles`.
  public static <C, V extends Enum<V>, S extends Enum<S>>
      StyleRecipe<ComponentStyle.Block<C>, V, S> component(
          Class<C> component, V variant, S size, ComponentStyle.Block<C> base) {
    Objects.requireNonNull(component);
    return new StyleRecipe<>(
        base, variant, size, ComponentStyle.Block::andThen, Map.of(), Map.of(), Map.of());
  }

  /// Derives a recipe with the same rules and different choices for [#defaults], [#forVariant] and
  /// [#forSize]. Explicit [#resolve] calls still select exactly the supplied choices.
  public StyleRecipe<B, V, S> withDefaults(V variant, S size) {
    return new StyleRecipe<>(base, variant, size, compose, variants, sizes, combinations);
  }

  /// Extends the shared base in call order, before any variant, size or combination rules. For a
  /// final override, apply a block after the resolved recipe on the instance instead.
  public StyleRecipe<B, V, S> base(B rules) {
    return new StyleRecipe<>(
        compose.apply(base, rules),
        defaultVariant,
        defaultSize,
        compose,
        variants,
        sizes,
        combinations);
  }

  /// Extends one variant at every size.
  public StyleRecipe<B, V, S> variant(V variant, B rules) {
    return new StyleRecipe<>(
        base,
        defaultVariant,
        defaultSize,
        compose,
        extend(variants, variant, rules),
        sizes,
        combinations);
  }

  /// Extends one size for every variant.
  public StyleRecipe<B, V, S> size(S size, B rules) {
    return new StyleRecipe<>(
        base,
        defaultVariant,
        defaultSize,
        compose,
        variants,
        extend(sizes, size, rules),
        combinations);
  }

  /// Adds rules that apply only when both choices match.
  public StyleRecipe<B, V, S> combination(V variant, S size, B rules) {
    var key = new Pair<>(Objects.requireNonNull(variant), Objects.requireNonNull(size));
    return new StyleRecipe<>(
        base,
        defaultVariant,
        defaultSize,
        compose,
        variants,
        sizes,
        extend(combinations, key, rules));
  }

  private <K> Map<K, B> extend(Map<K, B> source, K key, B rules) {
    var copy = new HashMap<>(source);
    copy.merge(Objects.requireNonNull(key), rules, compose);
    return Map.copyOf(copy);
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
    var result = base;
    var surface = variants.get(Objects.requireNonNull(variant));
    if (surface != null) {
      result = compose.apply(result, surface);
    }
    var dimensions = sizes.get(Objects.requireNonNull(size));
    if (dimensions != null) {
      result = compose.apply(result, dimensions);
    }
    if (combinations.isEmpty()) {
      return result;
    }
    var pair = combinations.get(new Pair<>(variant, size));
    return pair == null ? result : compose.apply(result, pair);
  }
}
