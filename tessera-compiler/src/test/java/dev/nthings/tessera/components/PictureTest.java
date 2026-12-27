package dev.nthings.tessera.components;

import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderDocumentMain;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.ImageFocus;
import dev.nthings.tessera.document.components.HeroImage;
import dev.nthings.tessera.support.Diagnostics;
import org.junit.jupiter.api.Test;

class PictureTest {
  private static Image fallback() {
    return Image.of("/detail.png", "Harbor")
        .dimensions(500, 500)
        .element(s -> s.attr("crossorigin", "anonymous").attr("referrerpolicy", "no-referrer"));
  }

  @Test
  void disjointPreloadsMatchTheActualSources() {
    var picture =
        Picture.of(fallback())
            .at(640, 800, 500, ImageSources.single("/shore.png"))
            .at(
                960,
                1920,
                600,
                ImageSources.widths("90vw", new ImageSources.Width("/wide.png", 1920)));
    var page = renderDocumentMain(HeroImage.of(picture));
    var links = page.elements("head link[as=image]");
    assertThat(links).hasSize(3);
    var sources = page.elements("picture > source");
    assertThat(sources).hasSize(2);
    assertThat(sources.getFirst())
        .hasAttribute("width", "800")
        .hasAttribute("height", "500")
        .hasAttribute("media", "(width >= 640px) and (width < 960px)");
    assertThat(sources.getLast()).hasAttribute("media", "(width >= 960px)");
    for (int i = 0; i < sources.size(); i++) {
      assertThat(links.get(i))
          .hasAttribute("media", sources.get(i).attr("media"))
          .hasAttribute("imagesrcset", sources.get(i).attr("srcset"))
          .hasAttribute("crossorigin", "anonymous")
          .hasAttribute("referrerpolicy", "no-referrer")
          .hasAttribute("fetchpriority", "high")
          .doesNotHaveAttribute("href");
    }
    assertThat(links.getFirst()).doesNotHaveAttribute("imagesizes");
    assertThat(links.get(1)).hasAttribute("imagesizes", "90vw");
    assertThat(links.getLast())
        .hasAttribute("href", "/detail.png")
        .hasAttribute("media", "(width < 640px)");
    assertThat(page.element("picture > img:last-child"))
        .hasAttribute("alt", "Harbor")
        .hasAttribute("fetchpriority", "high")
        .doesNotHaveAttribute("loading");
    assertThat(renderMain(picture).element("picture img"))
        .hasAttribute("loading", "lazy")
        .doesNotHaveAttribute("fetchpriority");
  }

  @Test
  void enforcesOneHeroAndChecksUrlsOnAllSources() {
    var picture = Picture.of(fallback());
    assertThat(renderDocumentMain(HeroImage.of(picture)).element("head link[as=image]"))
        .hasAttribute("href", "/detail.png")
        .hasAttribute("media", "all");
    assertThat(
            Diagnostics.rules(
                () -> renderDocumentMain(HeroImage.of(fallback()), HeroImage.of(picture))))
        .containsExactly("duplicate-hero-image");
    picture.at(640, 640, 400, ImageSources.single("javascript:alert(1)"));
    assertThat(Diagnostics.rules(() -> renderMain(picture))).containsExactly("script-url");
  }

  @Test
  void reportsAFixedRatioThatWouldStretchTheSources() {
    var ratio = fallback().element(img -> img.aspectRatio(1, 1));
    var files = ImageSources.single("/wide.png");
    var stretched = Picture.of(ratio).at(640, 1200, 300, files);
    assertThat(Diagnostics.rules(() -> renderMain(stretched))).containsExactly("picture-ratio");
    assertThat(Diagnostics.rules(() -> renderDocumentMain(HeroImage.of(stretched))))
        .containsExactly("picture-ratio");
    var raw =
        Elements.picture()
            .children(Elements.source().attr("srcset", "/wide.png"), ratio.toTagElement());
    assertThat(Diagnostics.rules(() -> renderMain(raw))).containsExactly("picture-ratio");

    var cropped =
        fallback().element(img -> img.styles(new ImageFocus(500, 500, 250, 250).crop(1, 1)));
    var automatic = fallback().element(img -> img.css("aspect-ratio", "auto 1 / 1"));
    var page =
        renderMain(
            Picture.of(ratio),
            Picture.of(cropped).at(640, 1200, 300, files),
            Picture.of(automatic).at(640, 1200, 300, files));
    assertThat(page.elements("picture")).hasSize(3);
  }

  @Test
  void rejectsOverlappingRangesAndMissingDimensions() {
    var files = ImageSources.single("/wide.jpg");
    var picture = Picture.of(fallback());
    assertThatIllegalArgumentException().isThrownBy(() -> picture.at(0, 20, 10, files));
    assertThatIllegalArgumentException().isThrownBy(() -> picture.at(640, 0, 10, files));
    assertThatIllegalArgumentException().isThrownBy(() -> picture.at(640, 20, -1, files));
    picture.at(640, 20, 10, files);
    assertThatIllegalArgumentException().isThrownBy(() -> picture.at(640, 20, 10, files));
    assertThatIllegalArgumentException().isThrownBy(() -> picture.at(320, 20, 10, files));
  }
}
