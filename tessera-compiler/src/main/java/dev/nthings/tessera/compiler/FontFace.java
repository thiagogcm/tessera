package dev.nthings.tessera.compiler;

import com.google.errorprone.annotations.CheckReturnValue;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.owasp.encoder.Encode;

/// A self-hosted font file, registered on a site with [SiteDefinition#withFonts(List)]. The site
/// publishes the file, its stylesheet declares the `@font-face` rule with `font-display: swap`, and
/// with [#withPreload()] every page links the file with `<link rel="preload" as="font">`. Point a
/// font token at the family to use it, such as `theme.with(Tokens.FONT_BODY,
/// FontStack.of(FontStack.named("Inter"), FontStack.Generic.SYSTEM_UI))`.
///
/// ```java
/// site.withFonts(
///     List.of(
///         FontFace.of("Inter", Asset.file("/fonts/inter.woff2", Path.of("fonts/inter.woff2")))
///             .withWeight(100, 900)
///             .withPreload()))
/// ```
@CheckReturnValue
public final class FontFace {
  private final String family;
  private final Asset file;
  private final String weight;
  private final String style;
  private final boolean preloaded;

  /// Throws IllegalArgumentException if `family` or `weight` is blank.
  private FontFace(String family, Asset file, String weight, String style, boolean preloaded) {
    if (family.isBlank()) {
      throw new IllegalArgumentException("Font family cannot be blank");
    }
    if (weight.isBlank()) {
      throw new IllegalArgumentException("Font weight cannot be blank");
    }
    this.family = family;
    this.file = Objects.requireNonNull(file);
    this.weight = weight;
    this.style = style;
    this.preloaded = preloaded;
  }

  public String family() {
    return family;
  }

  public Asset file() {
    return file;
  }

  public String weight() {
    return weight;
  }

  public String style() {
    return style;
  }

  public boolean preloaded() {
    return preloaded;
  }

  @Override
  public boolean equals(@Nullable Object other) {
    return this == other
        || (other instanceof FontFace that
            && family.equals(that.family)
            && file.equals(that.file)
            && weight.equals(that.weight)
            && style.equals(that.style)
            && preloaded == that.preloaded);
  }

  @Override
  public int hashCode() {
    return Objects.hash(family, file, weight, style, preloaded);
  }

  /// The upright, weight 400 face of `family` in `file`, not preloaded.
  public static FontFace of(String family, Asset file) {
    return new FontFace(family, file, "400", "normal", false);
  }

  /// The same face at `weight`, such as 600. Throws IllegalArgumentException outside 1 to 1000.
  @CheckReturnValue
  public FontFace withWeight(int weight) {
    checkWeight(weight);
    return new FontFace(family, file, Integer.toString(weight), style, preloaded);
  }

  /// The same face covering weights `min` to `max`, for a variable font. Throws
  /// IllegalArgumentException outside 1 to 1000 or when `min` is above `max`.
  @CheckReturnValue
  public FontFace withWeight(int min, int max) {
    checkWeight(min);
    checkWeight(max);
    if (min > max) {
      throw new IllegalArgumentException("Font weight range " + min + " " + max + " is reversed");
    }
    return new FontFace(family, file, min + " " + max, style, preloaded);
  }

  private static void checkWeight(int weight) {
    if (weight < 1 || weight > 1000) {
      throw new IllegalArgumentException("Font weight " + weight + " is outside 1 to 1000");
    }
  }

  /// The same face as the italic style.
  @CheckReturnValue
  public FontFace withItalic() {
    return new FontFace(family, file, weight, "italic", preloaded);
  }

  /// The same face, preloaded by every page. Preload only the faces the first screen uses.
  @CheckReturnValue
  public FontFace withPreload() {
    return new FontFace(family, file, weight, style, true);
  }

  /// The `@font-face` rules of `fonts`, in order.
  static String css(List<FontFace> fonts) {
    return fonts.stream().map(FontFace::rule).collect(Collectors.joining());
  }

  private String rule() {
    return "@font-face{font-family:\""
        + cssString(family)
        + "\";src:url(\""
        + cssString(file.path().value())
        + "\")"
        + format()
        + ";font-weight:"
        + weight
        + ";font-style:"
        + style
        + ";font-display:swap}";
  }

  /// `text` escaped for a double-quoted CSS string.
  private static String cssString(String text) {
    return text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\a ");
  }

  private String format() {
    return switch (file.contentType()) {
      case "font/woff2" -> " format(\"woff2\")";
      case "font/woff" -> " format(\"woff\")";
      case "font/ttf" -> " format(\"truetype\")";
      case "font/otf" -> " format(\"opentype\")";
      default -> "";
    };
  }

  /// The `<link rel="preload">` of this face.
  String preloadLink() {
    return "<link rel=\"preload\" href=\""
        + Encode.forHtmlAttribute(file.path().value())
        + "\" as=\"font\" type=\""
        + Encode.forHtmlAttribute(file.contentType())
        + "\" crossorigin>";
  }
}
