package dev.nthings.tessera.css;

/// The receivers of the CSS traits. Every trait writes through [#styles(StyleBlock)], so a target
/// only says where its declarations are kept.
interface StyleTarget<SELF extends StyleTarget<SELF>> {

  SELF self();

  /// Runs `block` on the declarations this target keeps.
  SELF styles(StyleBlock block);

  /// Declares `property: value` on `target` and returns it.
  static <S extends StyleTarget<S>> S put(
      StyleTarget<S> target, CssProperty property, String value) {
    return target.styles(style -> style.put(property, value));
  }

  static <S extends StyleTarget<S>> S put(
      StyleTarget<S> target, CssProperty property, CssValue value) {
    return put(target, property, value.toCss());
  }

  static <S extends StyleTarget<S>> S put(
      StyleTarget<S> target, CssProperty property, CssValue first, CssValue... rest) {
    var values = CssText.listOf(first, rest);
    return target.styles(style -> style.put(property, values));
  }
}
