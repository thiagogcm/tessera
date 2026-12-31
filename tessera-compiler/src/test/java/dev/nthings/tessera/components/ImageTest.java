package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.el;
import static dev.nthings.tessera.core.Elements.img;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalStateException;
import static dev.nthings.tessera.support.RenderedPage.renderDocumentMain;
import static dev.nthings.tessera.support.RenderedPage.renderMain;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.css.ImageFocus;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.components.HeroImage;
import dev.nthings.tessera.support.Diagnostics;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@DisplayName("Image")
class ImageTest {
  @Test
  void directStylingAndElementConfigurationShareOneHostInCallOrder() {
    var crop = new ImageFocus(1080, 600, 720, 210).crop(1, 1);
    var ref = ElementRef.page("coast");
    var image =
        Image.of("/coast.svg", "Lighthouse")
            .rounded(px(2))
            .element(img -> img.id(ref).rounded(px(6)))
            .styles(crop);
    var captured = DocumentElement.of(image);
    image.rounded(px(12));

    var actual = renderDocumentMain(captured);
    assertThat(actual.element("img#coast")).hasAttribute("loading", "lazy");
    assertThat(actual.ruleOf(actual.element("img#coast")))
        .contains("border-radius:6px", "object-fit:cover");
    var edited = renderMain(image);
    assertThat(edited.ruleOf(edited.element("img#coast"))).contains("border-radius:12px");
  }

  @Test
  @DisplayName("a loading value set on the img wins over the lazy default")
  void explicitLoadingWins() {
    var page =
        renderMain(
            Image.of("/assets/divider.svg", "")
                .dimensions(640, 8)
                .element(img -> img.ariaHidden(true).attr("loading", "eager")));

    assertThat(page.element("img"))
        .hasAttribute("aria-hidden", "true")
        .hasAttribute("loading", "eager");
  }

  static Stream<Arguments> inaccessibleImages() {
    return Stream.of(
        argumentSet(
            "empty alt, not hidden", Image.of("/a.png", "").dimensions(1, 1), "decorative-image"),
        argumentSet(
            "empty alt, unknown dimensions still checks decorative semantics",
            Image.of("/a.png", "").unknownDimensions(),
            "decorative-image"),
        argumentSet("no reserved space", Image.of("/a.png", "Chart"), "image-dimensions"),
        argumentSet(
            "raw img, no alt, unknown dimensions",
            el(HtmlTag.IMG).attr("src", "/a.png").unknownDimensions(),
            "image-alt"));
  }

  @ParameterizedTest
  @MethodSource("inaccessibleImages")
  @DisplayName("an image that would be misread or shift the layout is reported")
  void reportsInaccessibleImage(IntoElement image, String rule) {
    assertThat(Diagnostics.of(() -> renderMain(image)))
        .singleElement()
        .satisfies(d -> {
          assertThat(d.rule()).isEqualTo(rule);
          assertThat(d.tag()).isEqualTo("img");
        });
  }

  @Test
  @DisplayName(
      "unknownDimensions opts an image out of image-dimensions, including through HeroImage")
  void unknownDimensionsAllowsUnmeasuredImages() {
    var page =
        renderDocumentMain(
            HeroImage.of(Image.of("https://example.com/hero.jpg", "Hero").unknownDimensions()),
            Image.of("https://example.com/photo.jpg", "Photo").unknownDimensions(),
            img("https://example.com/inline.png", "Inline").unknownDimensions());

    assertThat(page.elements("img")).hasSize(3);
  }

  @Test
  @DisplayName("unknownDimensions is rejected on non-img tags")
  void unknownDimensionsRejectsNonImages() {
    assertThatIllegalStateException().isThrownBy(() -> div().unknownDimensions());
  }
}
