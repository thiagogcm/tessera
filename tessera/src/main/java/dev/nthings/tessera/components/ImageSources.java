package dev.nthings.tessera.components;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.core.TagElement;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.StringJoiner;
import org.jspecify.annotations.Nullable;

/// Resolution variants of one composition, for [Image#sources]. The browser chooses a file. The
/// original `src` remains available as the fallback.
///
/// ```java
/// var photos = ImageSources.widths("(width >= 60rem) 50vw, 100vw",
///     new ImageSources.Width("/small.webp", 480),
///     new ImageSources.Width("/large.webp", 1200));
/// Image.of("/large.webp", "Lighthouse").dimensions(1200, 800).sources(photos);
/// ```
@CheckReturnValue
public final class ImageSources {
  /// A file and its intrinsic width in pixels.
  public record Width(String src, int pixels) {
    public Width {
      checkUrl(src);
      if (pixels < 1) {
        throw new IllegalArgumentException("Image width must be positive");
      }
    }
  }

  /// A file and its pixel density relative to the displayed size.
  public record Density(String src, double scale) {
    public Density {
      checkUrl(src);
      if (!Double.isFinite(scale) || scale <= 0) {
        throw new IllegalArgumentException("Image density must be positive and finite");
      }
    }
  }

  private final String srcset;
  private final @Nullable String sizes;

  private ImageSources(StringJoiner candidates, @Nullable String sizes) {
    if (candidates.length() == 0) {
      throw new IllegalArgumentException("Expected at least one image candidate");
    }
    this.srcset = candidates.toString();
    this.sizes = sizes;
  }

  /// One file for a picture source without resolution variants.
  public static ImageSources single(String src) {
    checkUrl(src);
    return new ImageSources(new StringJoiner(", ").add(src), null);
  }

  /// Width descriptors with an authored HTML `sizes` expression. Supply one candidate per distinct
  /// width. The sizes describe the width at which the browser draws the whole image: the slot
  /// width, or more when a crop such as [dev.nthings.tessera.css.ImageFocus#crop] hides the sides.
  public static ImageSources widths(String sizes, Width... candidates) {
    if (sizes.isBlank()) {
      throw new IllegalArgumentException("Width candidates need a sizes expression");
    }
    var seen = new HashSet<Integer>();
    var files = new StringJoiner(", ");
    for (var candidate : candidates) {
      if (!seen.add(candidate.pixels)) {
        throw new IllegalArgumentException("Duplicate image width: " + candidate.pixels);
      }
      files.add(candidate.src + " " + candidate.pixels + "w");
    }
    return new ImageSources(files, sizes);
  }

  /// Density descriptors for a fixed-size image. The browser uses the fallback `src` as the 1x file
  /// when the set has no explicit 1x candidate.
  public static ImageSources densities(Density... candidates) {
    var seen = new HashSet<Double>();
    var files = new StringJoiner(", ");
    for (var candidate : candidates) {
      if (!seen.add(candidate.scale)) {
        throw new IllegalArgumentException("Duplicate image density: " + candidate.scale);
      }
      var scale = BigDecimal.valueOf(candidate.scale).stripTrailingZeros().toPlainString();
      files.add(candidate.src + " " + scale + "x");
    }
    return new ImageSources(files, null);
  }

  void apply(TagElement img) {
    img.attr("srcset", srcset);
    if (sizes == null) {
      img.removeAttr("sizes");
    } else {
      img.attr("sizes", sizes);
    }
  }

  private static void checkUrl(String src) {
    if (src.isBlank()
        || src.startsWith(",")
        || src.endsWith(",")
        || src.chars().anyMatch(c -> c <= ' ')) {
      throw new IllegalArgumentException("Expected a single encoded image candidate URL: " + src);
    }
  }
}
