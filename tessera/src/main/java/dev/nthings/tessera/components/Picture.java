package dev.nthings.tessera.components;

import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.TagHost;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.foundation.FluentBuilder;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import java.util.ArrayList;
import java.util.List;

/// A portable `<picture>` for different compositions of one subject. The fallback [Image] supplies
/// the smallest composition, alt text, styles and loading behavior. Add larger compositions in
/// increasing order of viewport width in CSS pixels. Each may have its own aspect ratio and
/// resolution candidates.
///
/// The fallback's styles apply to every composition. Give it [Image#dimensions(int, int)] rather
/// than a CSS `aspect-ratio`, which would stretch the others: the compiler reports `picture-ratio`
/// unless an `object-fit` crops them. Wrap the picture in `HeroImage.of(picture)` for matching
/// document preloads.
///
/// ```java
/// var cover = Picture.of(Image.of("/detail.webp", "The harbor").dimensions(600, 600))
///     .at(720, 1200, 480, ImageSources.single("/panorama.webp"));
/// ```
public final class Picture extends BuiltinComponent implements TagHost, FluentBuilder<Picture> {
  static {
    AuthoringAccess.registerPicture(Picture::fallbackMedia);
  }

  private record Source(int minimum, int width, int height, ImageSources files) {}

  private final Image fallback;
  private final List<Source> sources = new ArrayList<>();

  private Picture(Image fallback) {
    this.fallback = fallback;
  }

  /// Start with the image used below the first breakpoint and by browsers without picture support.
  public static Picture of(Image fallback) {
    return new Picture(fallback);
  }

  @Override
  public Picture self() {
    return this;
  }

  /// Select these files starting at `minimum` CSS pixels. The next breakpoint ends this range. The
  /// intrinsic dimensions reserve space while the selected file loads.
  public Picture at(int minimum, int width, int height, ImageSources files) {
    if (minimum <= 0 || (!sources.isEmpty() && minimum <= sources.getLast().minimum())) {
      throw new IllegalArgumentException("Picture breakpoints must be positive and increasing");
    }
    if (width <= 0 || height <= 0) {
      throw new IllegalArgumentException("Picture dimensions must be positive");
    }
    sources.add(new Source(minimum, width, height, files));
    return this;
  }

  /// Exclusive viewport range for preloading the fallback image.
  private String fallbackMedia() {
    return sources.isEmpty() ? "all" : below(sources.getFirst());
  }

  private static String below(Source source) {
    return "(width < " + source.minimum() + "px)";
  }

  private String range(int index) {
    var lower = "(width >= " + sources.get(index).minimum() + "px)";
    return index + 1 < sources.size() ? lower + " and " + below(sources.get(index + 1)) : lower;
  }

  /// A fresh picture with one source per range and the configured fallback image last.
  @Override
  public TagElement toTagElement() {
    var picture = Elements.picture();
    for (int i = 0; i < sources.size(); i++) {
      var source = sources.get(i);
      var tag =
          Elements.source().attr("media", range(i)).dimensions(source.width(), source.height());
      source.files().apply(tag);
      picture.child(tag);
    }
    return picture.child(fallback.toTagElement());
  }

  @Override
  IntoElement expand(ViewContext context) {
    return toTagElement();
  }
}
