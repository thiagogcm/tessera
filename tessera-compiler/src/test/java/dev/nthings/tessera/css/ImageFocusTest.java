package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.img;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.components.Image;
import dev.nthings.tessera.support.RenderedPage;
import java.util.regex.Pattern;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Image focus")
class ImageFocusTest {
  @Test
  @DisplayName("each crop reserves its ratio and keeps the focus point on the axis it cuts")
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
    var box = "display:block;inline-size:100%;block-size:auto;";
    assertThat(page.ruleOf(page.element("img")))
        .isEqualTo(
            box
                + "aspect-ratio:1 / 1;object-fit:cover;object-position:87.5% 50%;"
                + "@container coast (inline-size >= 480px){"
                + box
                + "aspect-ratio:3 / 1;object-fit:cover;object-position:50% 12.5%}");
  }

  @Test
  @DisplayName("a crop stops at the edge of the source when the focus point is near it")
  void clampsToSourceEdges() {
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
    assertThat(page.elements("img"))
        .extracting(image -> position(page, image))
        .containsExactly("0% 50%", "50% 100%", "50% 50%", "100% 50%");
  }

  @Test
  @DisplayName("a position set after the crop replaces the computed one")
  void explicitOffsetsOverrideTheCrop() {
    var page =
        renderMain(
            img("/a", "Light")
                .styles(new ImageFocus(200, 100, 10, 50).crop(1, 1))
                .objectPosition(CssLength.pct(100).minus(CssLength.px(10)), CssLength.rem(1)));
    assertThat(position(page, page.element("img"))).isEqualTo("calc(100% - 10px) 1rem");
  }

  /// The only `object-position` in the rule of `image`.
  private static String position(RenderedPage page, Element image) {
    var declarations =
        Pattern.compile("object-position:([^;}]+)")
            .matcher(page.ruleOf(image))
            .results()
            .map(match -> match.group(1))
            .toList();
    assertThat(declarations).hasSize(1);
    return declarations.getFirst();
  }

  @Test
  @DisplayName("rejects empty sources, points outside them and crops without area")
  void rejectsBadInputsAtAuthoringTime() {
    assertThatIllegalArgumentException().isThrownBy(() -> new ImageFocus(0, 2, 0, 0));
    assertThatIllegalArgumentException().isThrownBy(() -> new ImageFocus(2, 2, -1, 1));
    assertThatIllegalArgumentException().isThrownBy(() -> new ImageFocus(2, 2, 1, 3));
    assertThatIllegalArgumentException().isThrownBy(() -> new ImageFocus(2, 2, 1, 1).crop(1, 0));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> img("/x", "X").objectPosition(CssLength.auto(), CssLength.px(1)));
  }
}
