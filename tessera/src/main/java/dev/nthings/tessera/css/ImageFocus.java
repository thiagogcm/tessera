package dev.nthings.tessera.css;

import com.google.errorprone.annotations.CheckReturnValue;

/// A point to keep in view when cropping a photo or illustration. Supply the source dimensions and
/// the point measured from the top left in the same coordinate system. Reuse the point across
/// component sizes. All resolutions must show the same composition. On the fallback of a
/// [dev.nthings.tessera.components.Picture], the point also positions the artwork of every source.
///
/// ```java
/// var lantern = new ImageFocus(1080, 600, 720, 210);
/// img(src, "Lighthouse on a headland").styles(lantern.crop(1, 1))
///     .on(frame.atLeast(px(480)), lantern.crop(3, 1));
/// ```
@CheckReturnValue
public record ImageFocus(int width, int height, int x, int y) {
  public ImageFocus {
    if (width < 1 || height < 1) {
      throw new IllegalArgumentException("Source dimensions must be positive");
    }
    if (x < 0 || x > width || y < 0 || y > height) {
      throw new IllegalArgumentException("Focus must be inside the source bounds");
    }
  }

  /// A block image filling the available inline size at the given width-to-height ratio. Centers
  /// the focus on the cropped axis as far as the edges allow. Apply the initial crop directly to
  /// reserve space before loading. Put borders and padding on a parent so the image content box
  /// keeps the target ratio.
  ///
  /// A crop narrower in proportion than the source draws the image wider than its box, by the
  /// source ratio divided by the crop ratio. Multiply the slot width by that factor in the `sizes`
  /// of [dev.nthings.tessera.components.ImageSources#widths].
  public StyleBlock crop(int across, int down) {
    if (across < 1 || down < 1) {
      throw new IllegalArgumentException("Crop ratio terms must be positive");
    }
    var horizontal = position(width, x, height, across, down);
    var vertical = position(height, y, width, down, across);
    return s ->
        s.block()
            .inlineSize(CssLength.pct(100))
            .blockSize(CssLength.auto())
            .aspectRatio(across, down)
            .objectFit(ObjectFit.COVER)
            .objectPosition(horizontal, vertical);
  }

  // object-position is a fraction of the excess, not a coordinate within the image.
  // Work in cross-products so almost equal aspect ratios keep their precision.
  private static CssLength position(
      int size, int point, int other, int numerator, int denominator) {
    long visible = (long) other * numerator;
    long excess = (long) size * denominator - visible;
    if (excess <= 0) {
      return CssLength.pct(50);
    }
    long twiceOffset = 2L * point * denominator - visible;
    return CssLength.pct(Math.clamp(50.0 * twiceOffset / excess, 0.0, 100.0));
  }
}
