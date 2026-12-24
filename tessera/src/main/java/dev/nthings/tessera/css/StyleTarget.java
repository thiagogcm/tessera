package dev.nthings.tessera.css;

import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import java.util.ArrayList;
import java.util.List;

/// The receivers of the CSS traits. Writes go to declarations kept by each builder.
interface StyleTarget<SELF extends StyleTarget<SELF>> {

  SELF self();

  static Declarations declarations(StyleTarget<?> target) {
    return switch ((Styled<?>) target) {
      case Declarations declarations -> declarations;
      case TagElement element -> AuthoringAccess.tag(element).style;
    };
  }

  /// Declares `property: value` on `target` and returns it.
  static <S extends StyleTarget<S>> S put(
      StyleTarget<S> target, CssProperty property, String value) {
    declarations(target).put(property, value);
    return target.self();
  }

  static <S extends StyleTarget<S>> S put(
      StyleTarget<S> target, CssProperty property, CssValue value) {
    return put(target, property, value.toCss());
  }

  static <S extends StyleTarget<S>> S put(
      StyleTarget<S> target, CssProperty property, CssValue first, CssValue... rest) {
    var values = new ArrayList<CssValue>(List.of(rest));
    values.addFirst(first);
    declarations(target).put(property, values);
    return target.self();
  }
}
