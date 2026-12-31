package dev.nthings.tessera.internal.site;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.css.FontStack;
import dev.nthings.tessera.site.FontFace;
import java.util.List;
import java.util.stream.Collectors;

/// The CSS rules and early loads of the fonts of a site.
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
    return "url(\"" + file.url() + "\")" + (format.isEmpty() ? "" : " format(\"" + format + "\")");
  }

  static List<Asset> preloads(List<FontFace> fonts) {
    return fonts.stream().flatMap(face -> face.preload().stream()).distinct().toList();
  }
}
