package dev.nthings.tessera.css;

import dev.nthings.tessera.internal.foundation.Identifiers;

/// An enum whose constants are CSS keywords; the kebab-case constant name is the CSS value.
non-sealed interface CssKeyword extends CssValue {

  String name();

  @Override
  default String toCss() {
    return Identifiers.fromConstant(name());
  }
}
