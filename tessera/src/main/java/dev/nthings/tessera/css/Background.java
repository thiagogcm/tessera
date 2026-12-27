package dev.nthings.tessera.css;

import java.util.List;

/// A stack of independently positioned images over a fill. The fill is clipped to the last layer's
/// clip box, as defined by CSS. Apply with [Styled#background].
public record Background(CssColor fill, List<ImageLayer> layers) implements CssValue {
  public Background {
    layers = List.copyOf(layers);
    if (layers.isEmpty()) {
      throw new IllegalArgumentException("A background needs at least one image layer");
    }
  }

  /// Paint the layers in front-to-back order over `fill`.
  public static Background over(CssColor fill, ImageLayer... layers) {
    return new Background(fill, List.of(layers));
  }

  @Override
  public String toCss() {
    return CssText.joined(", ", layers) + " " + fill.toCss();
  }
}
