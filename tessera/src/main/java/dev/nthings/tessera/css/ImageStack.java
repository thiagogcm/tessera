package dev.nthings.tessera.css;

import java.util.List;
import java.util.StringJoiner;

/// Several images, first on top, told apart from one so that [ImageLayer] can refuse them.
record ImageStack(List<CssValue> layers) implements CssImage {

  /// The images of `layers` in order, with those of a nested stack in its place.
  static ImageStack of(List<CssValue> layers) {
    return new ImageStack(layers.stream().flatMap(layer -> layersOf(layer).stream()).toList());
  }

  private static List<CssValue> layersOf(CssValue image) {
    return image instanceof ImageStack stack ? stack.layers() : List.of(image);
  }

  /// The layers of `light` and `dark` paired from the top, because `light-dark()` takes one image
  /// for each scheme. The side with fewer layers has `none` for the rest.
  static String lightDark(CssValue light, CssValue dark) {
    var lights = layersOf(light);
    var darks = layersOf(dark);
    var text = new StringJoiner(", ");
    for (var i = 0; i < Math.max(lights.size(), darks.size()); i++) {
      var day = i < lights.size() ? lights.get(i).toCss() : "none";
      var night = i < darks.size() ? darks.get(i).toCss() : "none";
      text.add(day.equals(night) ? day : "light-dark(" + day + ", " + night + ")");
    }
    return text.toString();
  }

  @Override
  public String toCss() {
    return CssText.joined(", ", layers);
  }
}
