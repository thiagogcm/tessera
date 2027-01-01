package dev.nthings.tessera.image;

import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.catchThrowable;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.Picture;
import dev.nthings.tessera.document.components.HeroImage;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import dev.nthings.tessera.support.RenderedPage;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ImageVariantsTest {
  private static BufferedImage flag(int width, int height, Color color, boolean alpha) {
    var image =
        new BufferedImage(
            width, height, alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
    var g = image.createGraphics();
    try {
      g.setColor(color);
      g.fillRect(0, 0, width / 2, height);
      if (!alpha) {
        g.setColor(Color.BLUE);
        g.fillRect(width / 2, 0, width / 2, height);
      }
    } finally {
      g.dispose();
    }
    return image;
  }

  private static byte[] bytes(BufferedImage image, String format) throws IOException {
    var output = new ByteArrayOutputStream();
    ImageIO.write(image, format, output);
    return output.toByteArray();
  }

  private static Asset flagPng(Color color) throws IOException {
    return Asset.of("/images/flag.png", bytes(flag(128, 96, color, true), "png"));
  }

  private static BufferedImage decode(Asset file) throws IOException {
    return ImageIO.read(new ByteArrayInputStream(file.content()));
  }

  @Test
  void publishesOnlyDistinctSizesAndPreservesTransparency() throws IOException {
    var small = ImageVariants.of(flagPng(Color.RED), "64px", 64, 32, 64);
    var wide =
        ImageVariants.of(
            Asset.of("/wide.png", bytes(flag(320, 160, Color.RED, true), "png")),
            "100vw",
            160,
            640,
            320);
    var photo =
        Picture.of(small.image("A red flag")).at(720, wide.width(), wide.height(), wide.sources());
    var site =
        SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Flags", HeroImage.of(photo))))
            .withAssets(Stream.concat(small.assets().stream(), wide.assets().stream()).toList());
    var compiled = Compiler.forSite().compile(site);
    var page = RenderedPage.of(compiled, "/");

    assertThat(compiled.assets()).doesNotContainKeys("/images/flag.png", "/wide.png");
    assertThat(small.assets()).hasSize(2);
    assertThat(wide.assets()).hasSize(2);
    var first = small.assets().getFirst().path().value();
    var pixels = decode(compiled.assets().get(first));
    assertThat(pixels.getWidth()).isEqualTo(32);
    assertThat(pixels.getHeight()).isEqualTo(24);
    assertThat(pixels.getRGB(4, 4)).isEqualTo(Color.RED.getRGB());
    assertThat(pixels.getRGB(28, 4) >>> 24).isZero();
    var fallback = small.fallback().path().value();
    assertThat(page.element("img"))
        .hasAttribute("src", fallback)
        .hasAttribute("width", "64")
        .hasAttribute("height", "48")
        .hasAttribute("srcset", first + " 32w, " + fallback + " 64w");
    var source = page.element("picture source");
    assertThat(source)
        .hasAttribute("width", "320")
        .hasAttribute("height", "160")
        .hasAttribute(
            "srcset",
            wide.assets().getFirst().path() + " 160w, " + wide.fallback().path() + " 320w");
    assertThat(page.element("link[as=image]:not([href])"))
        .hasAttribute("imagesrcset", source.attr("srcset"))
        .hasAttribute("imagesizes", "100vw");
  }

  @Test
  void reusesOnlyMatchingWidthsAndRepairsTruncatedCacheFiles(@TempDir Path cache)
      throws IOException {
    var source = flagPng(Color.RED);
    var first = ImageVariants.cached(cache, source, "100vw", 32);
    Path entry;
    try (var files = Files.list(cache)) {
      entry = files.findFirst().orElseThrow();
    }
    var previousBuild = FileTime.fromMillis(1_700_000_000_000L);
    Files.setLastModifiedTime(entry, previousBuild);
    var anotherPage = ImageVariants.cached(cache, source, "50vw", 64, 32);
    assertThat(Files.getLastModifiedTime(entry)).isEqualTo(previousBuild);
    assertThat(anotherPage.assets().getFirst()).isEqualTo(first.fallback());
    assertThat(anotherPage.assets()).isEqualTo(ImageVariants.of(source, "100vw", 32, 64).assets());

    var edited = ImageVariants.cached(cache, flagPng(Color.BLUE), "100vw", 32);
    assertThat(edited.fallback().path()).isNotEqualTo(first.fallback().path());
    assertThat(decode(edited.fallback()).getRGB(4, 4)).isEqualTo(Color.BLUE.getRGB());
    Files.writeString(entry, "partial");
    assertThat(ImageVariants.cached(cache, source, "100vw", 32).fallback())
        .isEqualTo(first.fallback());
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 6})
  void wideWidthsDoNotChangeNarrowOnes(int orientation) throws IOException {
    var source =
        withChunk(
            bytes(flag(643, 331, Color.RED, true), "png"),
            "eXIf",
            exif(orientation, ByteOrder.BIG_ENDIAN));
    var together = ImageVariants.of(source, "100vw", 17, 70, 80, 150, 640).assets();

    var alone = new ArrayList<Asset>();
    for (var width : new int[] {17, 70, 80, 150, 640}) {
      alone.addAll(ImageVariants.of(source, "100vw", width).assets());
    }
    assertThat(together).isEqualTo(alone);
  }

  @ParameterizedTest
  @CsvSource({
    "1,160,80,true",
    "2,160,80,false",
    "3,160,80,false",
    "4,160,80,true",
    "5,80,160,true",
    "6,80,160,true",
    "7,80,160,false",
    "8,80,160,false"
  })
  void orientsJpegPixelsBeforeLimitingWidths(int orientation, int width, int height, boolean red)
      throws IOException {
    var jpg = bytes(flag(160, 80, Color.RED, false), "jpeg");
    var metadata = exif(orientation, ByteOrder.BIG_ENDIAN);
    var tagged =
        ByteBuffer.allocate(jpg.length + metadata.length + 10)
            .put(jpg, 0, 2)
            .putShort((short) 0xFFE1)
            .putShort((short) (8 + metadata.length))
            .putInt(0x45786966)
            .putShort((short) 0)
            .put(metadata)
            .put(jpg, 2, jpg.length - 2);
    var variants = ImageVariants.of(Asset.of("/flag.jpg", tagged.array()), "100vw", 40, 640);
    var full = decode(variants.fallback());
    var preview = decode(variants.assets().getFirst());
    assertThat(full.getWidth()).isEqualTo(width);
    assertThat(full.getHeight()).isEqualTo(height);
    assertThat(preview.getHeight()).isEqualTo(40 * height / width);
    assertThat(new Color(preview.getRGB(5, 5)).getRed()).isBetween(red ? 245 : 0, red ? 255 : 10);
  }

  @Test
  void keepsOriginalPixelsAtFullWidthWithoutTheirMetadata() throws IOException {
    var photo = new BufferedImage(160, 80, BufferedImage.TYPE_INT_RGB);
    var random = new Random(7);
    for (var i = 0; i < 160 * 80; i++) {
      photo.setRGB(i % 160, i / 160, random.nextInt(0x1000000));
    }
    var jpg = bytes(photo, "jpeg");
    var note = "Camera of Ada".getBytes(StandardCharsets.US_ASCII);
    var tagged = ByteBuffer.allocate(jpg.length + 3 * note.length + 8).put(jpg, 0, 2);
    for (var marker : new int[] {0xFFED, 0xFFFE}) {
      tagged.putShort((short) marker).putShort((short) (note.length + 2)).put(note);
    }
    tagged.put(jpg, 2, jpg.length - 2).put(note);
    var png = bytes(photo, "png");

    for (var source :
        List.of(
            Asset.of("/photo.jpg", tagged.array()),
            withChunk(png, "tEXt", note),
            withChunk(png, "eXIf", exif(1, ByteOrder.BIG_ENDIAN)))) {
      var published = ImageVariants.of(source, "100vw", 80, 640).fallback();
      assertThat(published.byteLength()).isLessThan(source.byteLength());
      assertThat(new String(published.content(), StandardCharsets.ISO_8859_1))
          .doesNotContain("Camera of Ada", "eXIf");
      assertThat(decode(published).getRGB(0, 0, 160, 80, null, 0, 160))
          .isEqualTo(decode(source).getRGB(0, 0, 160, 80, null, 0, 160));
    }
  }

  @Test
  void escapedUrlsReachFilesPublishedUnderTheirExactNames() throws IOException {
    var source = Asset.of("/gallery/100% red.png", flagPng(Color.RED).content());
    var photo = ImageVariants.of(source, "32px", 32, 64);
    var page = PageDocument.of("Flags", photo.image("Red flag"));
    var site =
        Compiler.forSite()
            .compile(
                SiteDefinition.of(SiteRoute.of("/", page))
                    .withAssets(photo.assets())
                    .withIcon(source));
    var result = RenderedPage.of(site, "/");
    assertThat(result.element("link[rel=icon]")).hasAttribute("href", "/gallery/100%25%20red.png");
    var image = result.element("img");
    assertThat(image.attr("srcset")).startsWith("/gallery/100%25%20red-");
    assertThat(image.attr("src")).isEqualTo(photo.fallback().url());
    assertThat(site.assets()).containsKey(photo.fallback().path().value());
  }

  @Test
  void readsLittleEndianPngOrientation() throws IOException {
    var source = withChunk("eXIf", exif(6, ByteOrder.LITTLE_ENDIAN));
    var image = decode(ImageVariants.of(source, "48px", 48).fallback());
    assertThat(image.getHeight()).isEqualTo(64);
    assertThat(image.getRGB(20, 10)).isEqualTo(Color.RED.getRGB());
    assertThat(image.getRGB(20, 54) >>> 24).isZero();
  }

  @Test
  void rejectsUnsupportedOrAnimatedSourcesAndOversizedHeaders() throws IOException {
    var animated = withChunk("acTL", ByteBuffer.allocate(8).putInt(2).putInt(0).array());
    assertThatIllegalArgumentException()
        .isThrownBy(() -> ImageVariants.of(animated, "100vw", 48))
        .withMessageContaining("Animated PNG");
    var oversized = flagPng(Color.RED).content();
    ByteBuffer.wrap(oversized).putInt(16, 20_000).putInt(20, 20_000);
    var crc = new CRC32();
    crc.update(oversized, 12, 17);
    ByteBuffer.wrap(oversized).putInt(29, (int) crc.getValue());
    assertThatIllegalArgumentException()
        .isThrownBy(() -> ImageVariants.of(Asset.of("/big.png", oversized), "100vw", 48))
        .withMessageContaining("40 megapixels");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> ImageVariants.of(Asset.text("/art.svg", "<svg/>"), "100vw", 48));
  }

  @ParameterizedTest
  @ValueSource(strings = {"png", "jpeg"})
  void reportsDamagedFilesAsInvalidImages(String format) throws IOException {
    var whole = bytes(flag(16, 12, Color.RED, false), format);
    var random = new Random(1);
    for (var i = 0; i < 600; i++) {
      var damaged = Arrays.copyOf(whole, i % 2 == 0 ? random.nextInt(whole.length) : whole.length);
      if (damaged.length > 2) {
        damaged[2 + random.nextInt(damaged.length - 2)] = (byte) random.nextInt();
      }
      var failure =
          catchThrowable(() -> ImageVariants.of(Asset.of("/damaged." + format, damaged), "8px", 8));
      if (failure != null) {
        assertThat(failure)
            .isInstanceOfAny(IllegalArgumentException.class, UncheckedIOException.class);
      }
    }
  }

  private static byte[] exif(int orientation, ByteOrder order) {
    return ByteBuffer.allocate(26)
        .order(order)
        .putShort((short) (order == ByteOrder.BIG_ENDIAN ? 0x4D4D : 0x4949))
        .putShort((short) 42)
        .putInt(8)
        .putShort((short) 1)
        .putShort((short) 0x112)
        .putShort((short) 3)
        .putInt(1)
        .putShort((short) orientation)
        .putShort((short) 0)
        .putInt(0)
        .array();
  }

  private static Asset withChunk(String type, byte[] data) throws IOException {
    return withChunk(flagPng(Color.RED).content(), type, data);
  }

  private static Asset withChunk(byte[] png, String type, byte[] data) {
    var chunk =
        ByteBuffer.allocate(data.length + 12)
            .putInt(data.length)
            .put(type.getBytes(StandardCharsets.US_ASCII))
            .put(data);
    var crc = new CRC32();
    crc.update(chunk.array(), 4, data.length + 4);
    chunk.putInt((int) crc.getValue());
    var tagged =
        ByteBuffer.allocate(png.length + chunk.capacity())
            .put(png, 0, 33)
            .put(chunk.array())
            .put(png, 33, png.length - 33);
    return Asset.of("/tagged.png", tagged.array());
  }
}
