package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import org.junit.jupiter.api.Test;

class FluidRangeTest {
  @Test
  void reusesAnchorsAndKeepsSmallSlopesAsRatios() {
    var widths = new CssLength[] {px(320), px(480), px(2480)};
    var range = FluidRange.container(widths);
    widths[0] = px(100);
    var page =
        renderMain(
            div()
                .fontSize(range.scale(px(20), px(28), px(28.125)))
                .gap(range.scale(px(10), px(8), px(8))));
    assertThat(page.css())
        .contains(
            "font-size:calc(",
            "100cqi - 320px",
            "100cqi - 480px",
            "160px) * 8) / 160",
            "2000px) * 0.125) / 2000",
            "gap:calc(10px - ");
    assertThat(range.scale(px(8), px(8), px(8)).toCss()).isEqualTo("8px");
  }

  @Test
  void viewportSupportsFractionalWidthsAndNegativeOutputs() {
    var range = FluidRange.viewport(rem(0), rem(20.25), rem(48));
    var value = range.scale(rem(-1), rem(2), rem(-2));
    assertThat(value.plus(rem(1)).toCss())
        .contains("100dvw - 0rem", "100dvw - 20.25rem", "27.75rem) * 4) / 27.75", "+ 1rem");
  }

  @Test
  void rejectsUnknownOrAmbiguousInputsBeforeRendering() {
    assertThatIllegalArgumentException().isThrownBy(() -> FluidRange.container(px(10)));
    assertThatIllegalArgumentException().isThrownBy(() -> FluidRange.viewport(px(-1), px(0)));
    for (var stop :
        new CssLength[] {
          px(1), px(10.0001), rem(12), CssLength.auto(), CssLength.pct(50), Tokens.SPACE_2
        }) {
      assertThatIllegalArgumentException().isThrownBy(() -> FluidRange.container(px(10), stop));
    }
    assertThatIllegalArgumentException()
        .isThrownBy(() -> FluidRange.container(CssLength.em(20), CssLength.em(40)))
        .withMessageContaining("font size");
    var range = FluidRange.container(px(0), px(2));
    assertThatIllegalArgumentException().isThrownBy(() -> range.scale(px(10)));
    assertThatIllegalArgumentException().isThrownBy(() -> range.scale(px(10), px(20), px(30)));
    assertThatIllegalArgumentException().isThrownBy(() -> range.scale(rem(1), rem(2)));
    assertThatIllegalArgumentException().isThrownBy(() -> range.scale(px(1), CssLength.auto()));
  }
}
