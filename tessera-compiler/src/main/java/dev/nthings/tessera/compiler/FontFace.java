package dev.nthings.tessera.compiler;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.FontStack;
import dev.nthings.tessera.css.Styled;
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
  private final String stretch;
  private final boolean preloaded;

  /// Throws IllegalArgumentException if `family` is blank.
  private FontFace(
      String family, Asset file, String weight, String style, String stretch, boolean preloaded) {
    if (family.isBlank()) {
      throw new IllegalArgumentException("Font family cannot be blank");
    }
    this.family = family;
    this.file = Objects.requireNonNull(file);
    this.weight = weight;
    this.style = style;
    this.stretch = stretch;
    this.preloaded = preloaded;
  }

  Asset file() {
    return file;
  }

  boolean preloaded() {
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
            && stretch.equals(that.stretch)
            && preloaded == that.preloaded);
  }

  @Override
  public int hashCode() {
    return Objects.hash(family, file, weight, style, stretch, preloaded);
  }

  /// The upright, weight 400 face of `family` in `file`, not preloaded.
  public static FontFace of(String family, Asset file) {
    return new FontFace(family, file, "400", "normal", "100%", false);
  }

  /// The same face at `weight`, such as 600. Throws IllegalArgumentException outside 1 to 1000.
  public FontFace withWeight(int weight) {
    checkWeight(weight);
    return new FontFace(family, file, Integer.toString(weight), style, stretch, preloaded);
  }

  /// The same face covering weights `min` to `max`, for a variable font. Throws
  /// IllegalArgumentException outside 1 to 1000 or when `min` is above `max`.
  public FontFace withWeight(int min, int max) {
    checkWeight(min);
    checkWeight(max);
    if (min > max) {
      throw new IllegalArgumentException("Font weight range " + min + " " + max + " is reversed");
    }
    return new FontFace(family, file, min + " " + max, style, stretch, preloaded);
  }

  private static void checkWeight(int weight) {
    if (weight < 1 || weight > 1000) {
      throw new IllegalArgumentException("Font weight " + weight + " is outside 1 to 1000");
    }
  }

  /// The width range of a variable font, as percentages of normal width. Elements can request a
  /// width with [Styled#fontStretch(double)]. Both bounds must be finite and nonnegative, and `min`
  /// must not exceed `max`.
  public FontFace withStretch(double min, double max) {
    if (!Double.isFinite(min) || !Double.isFinite(max) || min < 0 || min > max) {
      throw new IllegalArgumentException("Invalid font stretch range: " + min + "% " + max + "%");
    }
    var range = CssLength.pct(min).toCss() + " " + CssLength.pct(max).toCss();
    return new FontFace(family, file, weight, style, range, preloaded);
  }

  /// The same face as the italic style.
  public FontFace withItalic() {
    return new FontFace(family, file, weight, "italic", stretch, preloaded);
  }

  /// The same face, preloaded by every page. Preload only the faces the first screen uses.
  public FontFace withPreload() {
    return new FontFace(family, file, weight, style, stretch, true);
  }

  /// The `@font-face` rules of `fonts`, in order.
  static String css(List<FontFace> fonts) {
    return fonts.stream().map(FontFace::rule).collect(Collectors.joining());
  }

  private String rule() {
    // An output path holds no backslash or line break, so only a quote needs escaping.
    return "@font-face{font-family:"
        + FontStack.named(family).toCss()
        + ";src:url(\""
        + file.path().value().replace("\"", "\\\"")
        + "\");font-weight:"
        + weight
        + ";font-style:"
        + style
        + (stretch.equals("100%") ? "" : ";font-stretch:" + stretch)
        + ";font-display:swap}";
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
