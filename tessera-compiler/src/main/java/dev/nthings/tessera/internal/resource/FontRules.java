package dev.nthings.tessera.internal.resource;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.css.FontStack;
import dev.nthings.tessera.site.FontFace;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

/// The CSS rules and early loads of the published fonts.
public final class FontRules {
  private FontRules() {}

  public static String css(List<FontFace> fonts, Function<Asset, String> url) {
    return fonts.stream().map(font -> rule(font, url)).collect(Collectors.joining());
  }

  private static String rule(FontFace font, Function<Asset, String> url) {
    return "@font-face{font-family:"
        + FontStack.named(font.family()).toCss()
        + ";src:"
        + font.files().stream().map(file -> source(file, url)).collect(Collectors.joining(","))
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

  private static String source(Asset file, Function<Asset, String> url) {
    var format =
        switch (file.contentType()) {
          case "font/woff2" -> "woff2";
          case "font/woff" -> "woff";
          case "font/ttf" -> "truetype";
          case "font/otf" -> "opentype";
          default -> "";
        };
    return "url(\""
        + url.apply(file)
        + "\")"
        + (format.isEmpty() ? "" : " format(\"" + format + "\")");
  }

  public static List<Asset> preloads(List<FontFace> fonts) {
    return fonts.stream().flatMap(face -> face.preload().stream()).distinct().toList();
  }
}
