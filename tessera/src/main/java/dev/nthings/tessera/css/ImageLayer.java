package dev.nthings.tessera.css;

import com.google.errorprone.annotations.CheckReturnValue;
import org.jspecify.annotations.Nullable;

/// One image, positioned and sized independently in a background or mask. The first layer is
/// closest to the reader. Each refinement returns a copy.
@CheckReturnValue
public final class ImageLayer implements CssValue {
  /// Where to position and clip the image.
  public enum Box implements CssKeyword {
    BORDER_BOX,
    PADDING_BOX,
    CONTENT_BOX
  }

  /// How to tile the image.
  public enum Repeat implements CssKeyword {
    NO_REPEAT,
    REPEAT,
    REPEAT_X,
    REPEAT_Y,
    SPACE,
    ROUND
  }

  private final CssImage image;
  private final String position;
  private final String size;
  private final Repeat repeat;
  private final @Nullable Box box;

  private ImageLayer(
      CssImage image, String position, String size, Repeat repeat, @Nullable Box box) {
    this.image = image;
    this.position = position;
    this.size = size;
    this.repeat = repeat;
    this.box = box;
  }

  /// Centered at natural size without tiling. Gradients fill the positioning area. Throws
  /// IllegalArgumentException for a stack from [CssImage#of(CssImage, CssImage...)], whose images
  /// each need their own layer.
  public static ImageLayer of(CssImage image) {
    if (SchemePair.light(image) instanceof ImageStack
        || SchemePair.dark(image) instanceof ImageStack) {
      throw new IllegalArgumentException("Give each image of a stack its own layer");
    }
    return new ImageLayer(image, "center", "auto", Repeat.NO_REPEAT, null);
  }

  /// Offsets from the left and top. Percentages refer to the space left after sizing the image.
  public ImageLayer at(CssLength x, CssLength y) {
    return new ImageLayer(image, CssText.spaced(x, y).toCss(), size, repeat, box);
  }

  /// The size of one tile.
  public ImageLayer size(CssLength width, CssLength height) {
    return sized(CssText.spaced(width, height).toCss());
  }

  /// Fill the box, cropping any excess.
  public ImageLayer cover() {
    return sized("cover");
  }

  /// Fit the whole image inside the box.
  public ImageLayer contain() {
    return sized("contain");
  }

  private ImageLayer sized(String value) {
    return new ImageLayer(image, position, value, repeat, box);
  }

  /// Tile according to the given repeat mode.
  public ImageLayer repeat(Repeat value) {
    return new ImageLayer(image, position, size, value, box);
  }

  /// Set both the origin and clip to this box. Omit to keep the property's CSS defaults.
  public ImageLayer box(Box value) {
    return new ImageLayer(image, position, size, repeat, value);
  }

  @Override
  public String toCss() {
    return image.toCss()
        + " "
        + position
        + " / "
        + size
        + " "
        + repeat.toCss()
        + (box == null ? "" : " " + box.toCss());
  }
}
