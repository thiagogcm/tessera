package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.img;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderDocumentMain;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.components.ImageSources.Density;
import dev.nthings.tessera.components.ImageSources.Width;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.document.components.HeroImage;
import dev.nthings.tessera.support.Diagnostics;
import org.junit.jupiter.api.Test;

class ImageSourcesTest {
  private static final String SIZES = "(width >= 60rem) 50vw, 100vw";
  private static final ImageSources PHOTOS =
      ImageSources.widths(
          SIZES, new Width("/coast.webp?crop=0,0&width=400", 400), new Width("/full.webp", 1200));

  @Test
  void preloadMirrorsSourcesAndRequestAttributes() {
    var image =
        Image.of("/full.webp", "Headland")
            .dimensions(1200, 800)
            .sources(PHOTOS)
            .element(
                el -> el.attr("crossorigin", "anonymous").attr("referrerpolicy", "no-referrer"));
    var page = renderDocumentMain(HeroImage.of(image));
    var hero = page.element("img");
    assertThat(hero)
        .hasAttribute("src", "/full.webp")
        .hasAttribute("sizes", SIZES)
        .hasAttribute("srcset", "/coast.webp?crop=0,0&width=400 400w, /full.webp 1200w")
        .doesNotHaveAttribute("loading");
    assertThat(page.element("head link[as=image]"))
        .hasAttribute("href", hero.attr("src"))
        .hasAttribute("imagesrcset", hero.attr("srcset"))
        .hasAttribute("imagesizes", SIZES)
        .hasAttribute("crossorigin", "anonymous")
        .hasAttribute("referrerpolicy", "no-referrer");
    assertThat(renderMain(image).element("img"))
        .hasAttribute("loading", "lazy")
        .doesNotHaveAttribute("fetchpriority");
  }

  @Test
  void densityCandidatesReplaceWidthsWithoutLeavingStaleSizes() {
    var image =
        Image.of("/icon.svg", "Star")
            .dimensions(24, 24)
            .sources(PHOTOS)
            .sources(
                ImageSources.densities(
                    new Density("/medium.svg", 1.5), new Density("/large.svg", 2)));
    var page = renderDocumentMain(HeroImage.of(image));
    assertThat(page.element("img"))
        .hasAttribute("srcset", "/medium.svg 1.5x, /large.svg 2x")
        .doesNotHaveAttribute("sizes");
    assertThat(page.element("head link[as=image]"))
        .hasAttribute("imagesrcset", "/medium.svg 1.5x, /large.svg 2x")
        .doesNotHaveAttribute("imagesizes");
  }

  @Test
  void rejectsAmbiguousCandidates() {
    var first = new Width("/a", 100);
    assertThatIllegalArgumentException().isThrownBy(() -> ImageSources.widths("", first));
    assertThatIllegalArgumentException().isThrownBy(() -> ImageSources.widths(SIZES));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> ImageSources.widths(SIZES, first, new Width("/b", 100)));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> ImageSources.densities(new Density("/a", 2), new Density("/b", 2)));
    assertThatIllegalArgumentException().isThrownBy(() -> new Width("/a", 0));
    for (var scale : new double[] {0, -1, Double.NaN, Double.POSITIVE_INFINITY}) {
      assertThatIllegalArgumentException().isThrownBy(() -> new Density("/a", scale));
    }
    for (var url : new String[] {"", ",/a", "/a,", "/a b", "/a\n/b", "/a 1x, /b"}) {
      assertThatIllegalArgumentException().isThrownBy(() -> new Width(url, 100));
    }
  }

  @Test
  void checksRawCandidateUrlsIndividually() {
    var image = img("/fallback", "Scene").dimensions(200, 100);
    assertThat(
            Diagnostics.rules(() ->
                renderMain(
                    image.attr(
                        "srcset",
                        "data:image/png;base64,AAAA, /file?a=1,2 2x, javascript:alert(1) 3x"))))
        .containsExactly("script-url");
    assertThat(Diagnostics.rules(() -> renderMain(image.attr("srcset", "/a 1x, /b% 2x"))))
        .containsExactly("invalid-url");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> image.idRef("srcset", ElementRef.page("icon")));
  }
}
