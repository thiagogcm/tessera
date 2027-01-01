package dev.nthings.tessera.image;

import dev.nthings.tessera.asset.Asset;
import java.awt.AlphaComposite;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import org.jspecify.annotations.Nullable;

/// All java.desktop dependencies stay behind the build operation.
final class RasterImage {
  private RasterImage() {}

  record Variant(Asset asset, int width, int height) {}

  static List<Variant> generate(Asset asset, int[] requested, @Nullable Path directory)
      throws IOException {
    String format =
        switch (asset.contentType()) {
          case "image/png" -> "png";
          case "image/jpeg" -> "jpeg";
          default ->
              throw new IllegalArgumentException("Expected a static JPEG or PNG: " + asset.path());
        };
    var bytes = asset.content();
    if (bytes.length > 64 * 1024 * 1024) {
      throw new IllegalArgumentException("Source image exceeds 64 MiB");
    }
    int orientation = ImageMetadata.orientation(bytes, format);
    var reader = ImageIO.getImageReadersByFormatName(format).next();
    try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
      reader.setInput(input, true, true);
      int sourceWidth = orientation >= 5 ? reader.getHeight(0) : reader.getWidth(0);
      int sourceHeight = orientation >= 5 ? reader.getWidth(0) : reader.getHeight(0);
      if (sourceWidth <= 0 || sourceHeight <= 0 || (long) sourceWidth * sourceHeight > 40_000_000) {
        throw new IllegalArgumentException(
            "Invalid image dimensions or source exceeds 40 megapixels");
      }
      int[] widths =
          Arrays.stream(requested).map(w -> Math.min(w, sourceWidth)).distinct().sorted().toArray();
      long pixels =
          Arrays.stream(widths)
              .mapToLong(w -> (long) w * height(w, sourceWidth, sourceHeight))
              .sum();
      if (pixels > 80_000_000) {
        throw new IllegalArgumentException("Requested variants exceed 80 megapixels in total");
      }
      var cache = directory == null ? null : new ImageCache(directory, bytes, format);
      var path = asset.path().value();
      var stem =
          path.lastIndexOf('.') > path.lastIndexOf('/')
              ? path.substring(0, path.lastIndexOf('.'))
              : path;
      var extension = format.equals("png") ? ".png" : ".jpg";
      var variants = new ArrayDeque<Variant>(widths.length);
      Scaler scaler = null;
      // Widest first, so a narrower variant starts from the reductions the wider ones made.
      for (int i = widths.length - 1; i >= 0; i--) {
        int width = widths[i];
        int height = height(width, sourceWidth, sourceHeight);
        var encoded = cache == null ? ImageCache.MISS : cache.read(width);
        if (encoded.length == 0) {
          if (scaler == null) {
            scaler = new Scaler(reader.read(0), orientation);
          }
          encoded = encode(scaler.scale(width, height), format);
          if (width == sourceWidth && orientation == 1) {
            // Encoding pixels that did not change can only lose quality, and often adds bytes.
            var original = ImageMetadata.strip(bytes, format);
            encoded = original.length <= encoded.length ? original : encoded;
          }
          if (cache != null) {
            cache.write(width, encoded);
          }
        }
        var name = stem + "-" + width + "-" + ImageCache.fingerprint(encoded) + extension;
        variants.addFirst(new Variant(Asset.of(name, encoded), width, height));
      }
      return List.copyOf(variants);
    } finally {
      reader.dispose();
    }
  }

  private static int height(int width, int sourceWidth, int sourceHeight) {
    return Math.max(1, (int) Math.round((double) width * sourceHeight / sourceWidth));
  }

  /// Reduces an image to successively smaller sizes, by at most two in each pass to limit aliasing.
  /// The first pass also applies the EXIF transform. Premultiplied alpha keeps transparent edges
  /// free of color fringes.
  private static final class Scaler {
    private final int type;

    /// The source, or its smallest half that every size so far was made from.
    private BufferedImage image;

    /// The EXIF orientation still to apply to `image`.
    private int orientation;

    private Scaler(BufferedImage source, int orientation) {
      this.image = source;
      this.orientation = orientation;
      type =
          source.getColorModel().hasAlpha()
              ? BufferedImage.TYPE_INT_ARGB_PRE
              : BufferedImage.TYPE_INT_RGB;
    }

    /// The image at a size no larger than the one before.
    private BufferedImage scale(int width, int height) {
      int w = orientation >= 5 ? image.getHeight() : image.getWidth();
      int h = orientation >= 5 ? image.getWidth() : image.getHeight();
      for (; w / 2 > width && h / 2 > height; w /= 2, h /= 2) {
        image = draw(image, w / 2, h / 2, orientation);
        orientation = 1;
      }
      var result = image;
      int remaining = orientation;
      do {
        w = Math.max(width, w / 2);
        h = Math.max(height, h / 2);
        result = draw(result, w, h, remaining);
        remaining = 1;
      } while (w > width || h > height);
      return result;
    }

    private BufferedImage draw(BufferedImage source, int w, int h, int orientation) {
      var result = new BufferedImage(w, h, type);
      var g = result.createGraphics();
      try {
        g.setComposite(AlphaComposite.Src);
        g.setRenderingHint(
            RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.transform(transform(orientation, w, h));
        g.drawImage(source, 0, 0, orientation >= 5 ? h : w, orientation >= 5 ? w : h, null);
      } finally {
        g.dispose();
      }
      return result;
    }
  }

  private static AffineTransform transform(int orientation, int width, int height) {
    return switch (orientation) {
      case 2 -> new AffineTransform(-1, 0, 0, 1, width, 0);
      case 3 -> new AffineTransform(-1, 0, 0, -1, width, height);
      case 4 -> new AffineTransform(1, 0, 0, -1, 0, height);
      case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
      case 6 -> new AffineTransform(0, 1, -1, 0, width, 0);
      case 7 -> new AffineTransform(0, -1, -1, 0, width, height);
      case 8 -> new AffineTransform(0, -1, 1, 0, 0, height);
      default -> new AffineTransform();
    };
  }

  private static byte[] encode(BufferedImage image, String format) throws IOException {
    var bytes = new ByteArrayOutputStream();
    var writer = ImageIO.getImageWritersByFormatName(format).next();
    try (var out = new MemoryCacheImageOutputStream(bytes)) {
      writer.setOutput(out);
      var parameters = writer.getDefaultWriteParam();
      if (format.equals("jpeg")) {
        parameters.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        parameters.setCompressionQuality(0.9f);
      }
      writer.write(null, new IIOImage(image, null, null), parameters);
    } finally {
      writer.dispose();
    }
    return bytes.toByteArray();
  }
}
