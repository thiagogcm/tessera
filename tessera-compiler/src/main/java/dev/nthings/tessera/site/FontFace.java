package dev.nthings.tessera.site;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Styled;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/// A self-hosted face published by [SiteDefinition#withFonts(List)]. Its files are alternatives for
/// the same glyphs, in browser preference order. Give each script subset its own face with
/// [#withUnicodeRange]. Every face uses `font-display: swap`.
///
/// ```java
/// site.withFonts(
///     FontFace.of("Inter", latinWoff2, latinWoff)
///         .withWeight(100, 900)
///         .withUnicodeRange("U+0-FF", "U+20AC")
///         .withPreload(latinWoff2),
///     FontFace.of("Inter", greek).withWeight(100, 900).withUnicodeRange("U+370-3FF"))
/// ```
@CheckReturnValue
public final class FontFace {
  private static final Pattern RANGE =
      Pattern.compile("U\\+(?:[0-9A-F]{1,6}(?:-[0-9A-F]{1,6})?|[0-9A-F]{0,5}\\?{1,6})");

  private final String family;
  private final List<Asset> files;
  private final String weight;
  private final String style;
  private final String stretch;
  private final List<String> unicodeRange;
  private final @Nullable Asset preload;

  private FontFace(
      String family,
      List<Asset> files,
      String weight,
      String style,
      String stretch,
      List<String> unicodeRange,
      @Nullable Asset preload) {
    this.family = family;
    this.files = files;
    this.weight = weight;
    this.style = style;
    this.stretch = stretch;
    this.unicodeRange = unicodeRange;
    this.preload = preload;
  }

  public String family() {
    return family;
  }

  public String weight() {
    return weight;
  }

  public String style() {
    return style;
  }

  public String stretch() {
    return stretch;
  }

  /// Files for this face, in browser preference order.
  public List<Asset> files() {
    return files;
  }

  /// CSS ranges for this face. An empty list leaves coverage to the font.
  public List<String> unicodeRange() {
    return unicodeRange;
  }

  /// The single file selected for preloading on every page, if any.
  public Optional<Asset> preload() {
    return Optional.ofNullable(preload);
  }

  @Override
  public boolean equals(@Nullable Object other) {
    return this == other
        || (other instanceof FontFace that
            && family.equals(that.family)
            && files.equals(that.files)
            && weight.equals(that.weight)
            && style.equals(that.style)
            && stretch.equals(that.stretch)
            && unicodeRange.equals(that.unicodeRange)
            && Objects.equals(preload, that.preload));
  }

  @Override
  public int hashCode() {
    return Objects.hash(family, files, weight, style, stretch, unicodeRange, preload);
  }

  /// An upright, weight 400 face with an ordered list of file sources and no preload.
  public static FontFace of(String family, Asset preferred, Asset... alternatives) {
    if (family.isBlank()) {
      throw new IllegalArgumentException("Font family cannot be blank");
    }
    var files = new ArrayList<Asset>(alternatives.length + 1);
    files.add(preferred);
    files.addAll(List.of(alternatives));
    return new FontFace(family, List.copyOf(files), "400", "normal", "100%", List.of(), null);
  }

  /// The same face at `weight`, such as 600. Throws IllegalArgumentException outside 1 to 1000.
  public FontFace withWeight(int weight) {
    checkWeight(weight);
    return new FontFace(
        family, files, Integer.toString(weight), style, stretch, unicodeRange, preload);
  }

  /// The same face covering weights `min` to `max`, for a variable font. Throws
  /// IllegalArgumentException outside 1 to 1000 or when `min` is above `max`.
  public FontFace withWeight(int min, int max) {
    checkWeight(min);
    checkWeight(max);
    if (min > max) {
      throw new IllegalArgumentException("Font weight range " + min + " " + max + " is reversed");
    }
    return new FontFace(family, files, min + " " + max, style, stretch, unicodeRange, preload);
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
    return new FontFace(family, files, weight, style, range, unicodeRange, preload);
  }

  /// The same face as the italic style.
  public FontFace withItalic() {
    return new FontFace(family, files, weight, "italic", stretch, unicodeRange, preload);
  }

  /// Replaces the coverage of this face. Each argument is a CSS Unicode code point, inclusive
  /// interval or wildcard (e.g. U+20AC, U+0-FF, U+4??). Pass no values for the entire font.
  public FontFace withUnicodeRange(String... ranges) {
    var checked = List.of(ranges).stream().map(FontFace::checkRange).toList();
    return new FontFace(family, files, weight, style, stretch, checked, preload);
  }

  private static String checkRange(String input) {
    var range = input.toUpperCase(Locale.ROOT);
    if (RANGE.matcher(range).matches()) {
      var dash = range.indexOf('-');
      var first = range.substring(2, dash < 0 ? range.length() : dash);
      var last = dash < 0 ? first.replace('?', 'F') : range.substring(dash + 1);
      if (first.length() <= 6) {
        int low = Integer.parseInt(first.replace('?', '0'), 16);
        int high = Integer.parseInt(last, 16);
        if (low <= high && high <= Character.MAX_CODE_POINT) {
          return range;
        }
      }
    }
    throw new IllegalArgumentException("Invalid font Unicode range: " + input);
  }

  /// Preload one of this face's files on every page. Choose only a file needed on first paint.
  public FontFace withPreload(Asset source) {
    if (!files.contains(source)) {
      throw new IllegalArgumentException("Preloaded font must be a source of " + family);
    }
    return new FontFace(family, files, weight, style, stretch, unicodeRange, source);
  }
}
