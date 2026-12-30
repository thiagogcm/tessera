package dev.nthings.tessera.image;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.components.Image;
import dev.nthings.tessera.components.ImageSources;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// Resolution variants generated once from a local JPEG or PNG while assembling a site on the JVM.
/// Named modules using this operation should also declare `requires java.desktop;`. It works
/// headlessly. The browser receives ordinary image files and `srcset` descriptors.
///
/// ```java
/// var coast = ImageVariants.of(Asset.file("/img/coast.jpg", Path.of("coast.jpg")),
///     "(min-width: 60rem) 45vw, 100vw", 480, 960, 1440);
/// var photo = coast.image("A sailboat approaching the headland");
/// var site = SiteDefinition.of(route).withAssets(coast.assets());
/// ```
///
/// The largest generated width supplies the fallback. Each width is capped at the width after EXIF
/// rotation and duplicates collapse. The browser interprets the supplied HTML `sizes` expression.
/// Crops can require a wider image than their visible slot.
public final class ImageVariants {
  private final List<Asset> assets;
  private final ImageSources sources;
  private final int width;
  private final int height;

  private ImageVariants(List<RasterImage.Variant> files, String sizes) {
    assets = files.stream().map(RasterImage.Variant::asset).toList();
    var candidates =
        files.stream()
            .map(file -> new ImageSources.Width(file.asset().url(), file.width()))
            .toArray(ImageSources.Width[]::new);
    sources = ImageSources.widths(sizes, candidates);
    width = files.getLast().width();
    height = files.getLast().height();
  }

  /// Generates positive target widths as static JPEG or PNG images. Rejects unsupported formats,
  /// animated images and empty inputs. Limit the source to 64 MiB and 40 megapixels and all
  /// requested variants together to 80 megapixels.
  public static ImageVariants of(Asset source, String sizes, int... widths) {
    return generate(null, source, sizes, widths);
  }

  /// As [#of], reusing encoded widths in a trusted build cache across invocations. Put the cache
  /// outside the publication directory. It can be discarded between builds.
  public static ImageVariants cached(Path cache, Asset source, String sizes, int... widths) {
    return generate(Objects.requireNonNull(cache), source, sizes, widths);
  }

  private static ImageVariants generate(
      @Nullable Path cache, Asset source, String sizes, int[] widths) {
    if (sizes.isBlank() || widths.length == 0) {
      throw new IllegalArgumentException(
          "Expected a sizes expression and at least one image width");
    }
    for (var width : widths) {
      if (width < 1) {
        throw new IllegalArgumentException("Image width must be positive: " + width);
      }
    }
    try {
      return new ImageVariants(RasterImage.generate(source, widths, cache), sizes);
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot generate image variants for " + source.path(), e);
    }
  }

  /// The generated files to register with the site, ordered from smallest to largest width.
  public List<Asset> assets() {
    return assets;
  }

  public Asset fallback() {
    return assets.getLast();
  }

  public int width() {
    return width;
  }

  public int height() {
    return height;
  }

  /// The candidates for an image or a source of a picture.
  public ImageSources sources() {
    return sources;
  }

  /// A fresh image with intrinsic dimensions, fallback and candidates.
  public Image image(String alt) {
    return Image.of(fallback().url(), alt).dimensions(width, height).sources(sources);
  }
}
