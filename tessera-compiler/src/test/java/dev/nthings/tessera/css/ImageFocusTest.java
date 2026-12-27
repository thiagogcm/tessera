package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.img;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.components.Image;
import org.junit.jupiter.api.Test;

class ImageFocusTest {
  @Test
  void reservesSpaceAndRecomputesTheCroppedAxis() {
    var focus = new ImageFocus(1080, 600, 720, 210);
    var frame = Container.named("coast", Container.Type.INLINE_SIZE);
    var page =
        renderMain(
            Image.of("/coast.svg", "Light")
                .element(image ->
                    image
                        .styles(focus.crop(1, 1))
                        .on(frame.atLeast(CssLength.px(480)), focus.crop(3, 1))));
    assertThat(page.elements("img")).hasSize(1);
    assertThat(page.css())
        .contains(
            "inline-size:100%",
            "block-size:auto",
            "object-fit:cover",
            "aspect-ratio:1 / 1",
            "object-position:87.5% 50%",
            "@container coast (inline-size >= 480px)",
            "aspect-ratio:3 / 1",
            "object-position:50% 12.5%");
  }

  @Test
  void clampsToSourceEdgesAndHandlesMatchingRatios() {
    var corner = new ImageFocus(600, 400, 0, 400);
    var page =
        renderMain(
            img("/a", "Left").styles(corner.crop(1, 1)),
            img("/b", "Bottom").styles(corner.crop(2, 1)),
            img("/c", "All").styles(corner.crop(3, 2)),
            img("/d", "Large")
                .styles(
                    new ImageFocus(Integer.MAX_VALUE, 10, Integer.MAX_VALUE, 5)
                        .crop(1, Integer.MAX_VALUE)));
    assertThat(page.css())
        .contains(
            "object-position:0% 50%",
            "object-position:50% 100%", "object-position:50% 50%", "object-position:100% 50%");
  }

  @Test
  void explicitOffsetsOverrideTheCrop() {
    var page =
        renderMain(
            img("/a", "Light")
                .styles(new ImageFocus(200, 100, 10, 50).crop(1, 1))
                .objectPosition(CssLength.pct(100).minus(CssLength.px(10)), CssLength.rem(1)));
    assertThat(page.css())
        .contains("object-position:calc(100% - 10px) 1rem")
        .doesNotContain("object-position:0%");
  }

  @Test
  void rejectsBadInputsAtAuthoringTime() {
    assertThatIllegalArgumentException().isThrownBy(() -> new ImageFocus(0, 2, 0, 0));
    assertThatIllegalArgumentException().isThrownBy(() -> new ImageFocus(2, 2, -1, 1));
    assertThatIllegalArgumentException().isThrownBy(() -> new ImageFocus(2, 2, 1, 3));
    assertThatIllegalArgumentException().isThrownBy(() -> new ImageFocus(2, 2, 1, 1).crop(1, 0));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> img("/x", "X").objectPosition(CssLength.auto(), CssLength.px(1)));
  }
}
