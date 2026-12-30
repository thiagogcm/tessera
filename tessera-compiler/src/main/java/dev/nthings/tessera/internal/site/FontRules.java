package dev.nthings.tessera.internal.site;

import dev.nthings.tessera.asset.Asset;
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
    return "@font-face{font-family:"
        + FontStack.named(font.family()).toCss()
        + ";src:"
        + font.files().stream().map(FontRules::source).collect(Collectors.joining(","))
        + ";font-weight:"
        + font.weight()
        + ";font-style:"
        + font.style()
        + (font.stretch().equals("100%") ? "" : ";font-stretch:" + font.stretch())
        + (font.unicodeRange().isEmpty()
            ? ""
            : ";unicode-range:" + String.join(",", font.unicodeRange()))
        + ";font-display:swap}";
  }

  private static String source(Asset file) {
    var format =
        switch (file.contentType()) {
          case "font/woff2" -> "woff2";
          case "font/woff" -> "woff";
          case "font/ttf" -> "truetype";
          case "font/otf" -> "opentype";
          default -> "";
        };
    // An output path holds no backslash or line break, so only a quote needs escaping.
    var path = file.path().value().replace("\"", "\\\"");
    return "url(\"" + path + "\")" + (format.isEmpty() ? "" : " format(\"" + format + "\")");
  }

  static List<String> preloads(List<FontFace> fonts) {
    return fonts.stream()
        .flatMap(face -> face.preload().stream())
        .map(FontRules::preloadLink)
        .distinct()
        .toList();
  }

  private static String preloadLink(Asset file) {
    return "<link rel=\"preload\" href=\""
        + Encode.forHtmlAttribute(file.path().value())
        + "\" as=\"font\" type=\""
        + Encode.forHtmlAttribute(file.contentType())
        + "\" crossorigin>";
  }
}
