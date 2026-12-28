package dev.nthings.tessera.internal.site;

import dev.nthings.tessera.css.FontStack;
import dev.nthings.tessera.site.FontFace;
import java.util.List;
import java.util.stream.Collectors;
import org.owasp.encoder.Encode;

/// The CSS and HTML that load the fonts of a site.
final class FontRules {
  private FontRules() {}

  static String css(List<FontFace> fonts) {
    return fonts.stream().map(FontRules::rule).collect(Collectors.joining());
  }

  private static String rule(FontFace font) {
    // An output path holds no backslash or line break, so only a quote needs escaping.
    return "@font-face{font-family:"
        + FontStack.named(font.family()).toCss()
        + ";src:url(\""
        + font.file().path().value().replace("\"", "\\\"")
        + "\");font-weight:"
        + font.weight()
        + ";font-style:"
        + font.style()
        + (font.stretch().equals("100%") ? "" : ";font-stretch:" + font.stretch())
        + ";font-display:swap}";
  }

  static String preloadLink(FontFace font) {
    return "<link rel=\"preload\" href=\""
        + Encode.forHtmlAttribute(font.file().path().value())
        + "\" as=\"font\" type=\""
        + Encode.forHtmlAttribute(font.file().contentType())
        + "\" crossorigin>";
  }
}
