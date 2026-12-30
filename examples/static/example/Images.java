package example;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.document.components.HeroImage;
import dev.nthings.tessera.image.ImageVariants;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;

public class Images {
  public static void main(String[] args) throws IOException {
    // For a local file use Asset.file("/images/dawn.jpg", Path.of("dawn.jpg")).
    var sunrise = ImageVariants.of(artwork(), "100vw", 320, 640, 1280);
    var image =
        sunrise
            .image("A yellow sun rising above the water")
            .inlineSize(CssLength.pct(100))
            .blockSize(CssLength.auto());
    var home = PageDocument.of("Dawn", HeroImage.of(image));
    var site = SiteDefinition.of(SiteRoute.of("/", home)).withAssets(sunrise.assets());
    var result = Compiler.forSite().compile(site);
    assert result.page("/").html().contains("imagesrcset=");
    assert result.assets().containsKey(sunrise.fallback().path().value());
  }

  // Keep the example self-contained with one original raster.
  private static Asset artwork() throws IOException {
    var scene = new BufferedImage(1280, 640, BufferedImage.TYPE_INT_RGB);
    var g = scene.createGraphics();
    try {
      g.setColor(new Color(0xE9997C));
      g.fillRect(0, 0, 1280, 420);
      g.setColor(new Color(0xFFD571));
      g.fillOval(460, 150, 360, 360);
      g.setColor(new Color(0x205E70));
      g.fillRect(0, 420, 1280, 220);
    } finally {
      g.dispose();
    }
    var out = new ByteArrayOutputStream();
    ImageIO.write(scene, "png", out);
    return Asset.of("/images/dawn.png", out.toByteArray());
  }
}
