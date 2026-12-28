package dev.nthings.tessera.css;

import java.util.ArrayList;
import java.util.List;
import org.owasp.encoder.Encode;

/// A `font-family` list: a named family, a [Generic] family, a font family token, or several of
/// them in order of preference. Set it with [Styled#fontFamily(FontStack)], or give a
/// [DesignToken.FontFamily] a stack with [Theme#with].
public sealed interface FontStack extends CssValue
    permits CssText, FontStack.Generic, DesignToken.FontFamily {

  /// Generic families resolved by the platform.
  enum Generic implements FontStack, CssKeyword {
    SERIF,
    SANS_SERIF,
    MONOSPACE,
    SYSTEM_UI,
    UI_SANS_SERIF,
    UI_MONOSPACE
  }

  /// `first`, then `rest` in order, such as `"Georgia",serif`.
  static FontStack of(FontStack first, FontStack... rest) {
    var families = new ArrayList<FontStack>(rest.length + 1);
    families.add(first);
    families.addAll(List.of(rest));
    return new CssText(CssText.joined(",", families));
  }

  /// A family looked up by name, always quoted in CSS, so a name never reads as a generic family or
  /// another keyword.
  static FontStack named(String family) {
    return new CssText("\"" + Encode.forCssString(family) + "\"");
  }
}
