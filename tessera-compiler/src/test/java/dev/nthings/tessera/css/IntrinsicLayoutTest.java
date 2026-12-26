package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import org.junit.jupiter.api.Test;

class IntrinsicLayoutTest {
  @Test
  void composesOnExistingBoxesWithLocalOverrides() {
    var page =
        renderMain(
            div()
                .styles(Layout.center(rem(42)))
                .styles(Layout.stack(px(37)))
                .gap(Tokens.SPACE_3)
                .children(div().styles(Layout.cluster(px(8)))));
    assertThat(page.dom().select("main > div > div")).hasSize(1);
    assertThat(page.css())
        .contains(
            "max-inline-size:42rem",
            "margin-inline:auto",
            "flex-direction:column",
            "gap:var(--space-3)",
            "flex-direction:row",
            "flex-wrap:wrap",
            "align-items:center",
            "gap:8px")
        .doesNotContain("gap:37px");
  }

  @Test
  void sidebarReservesSpaceForTheGapAndKeepsSourceOrder() {
    var frame = Layout.sidebar(rem(12), rem(24), Tokens.SPACE_2);
    var page =
        renderMain(
            div()
                .styles(frame)
                .children(
                    div().styles(frame.content()).text("Article"),
                    div().styles(frame.side()).text("Index")));
    assertThat(page.dom().select("main > div > div").eachText())
        .containsExactly("Article", "Index");
    assertThat(page.css())
        .contains(
            "flex-basis:12rem",
            "flex-basis:max(24rem, calc((100% - 12rem) - var(--space-2)))",
            "min-inline-size:0px",
            "flex-grow:1",
            "flex-shrink:1");
  }

  @Test
  void switcherUsesContainerWidthsAsTheRoundingStep() {
    var columns = Layout.switcher(rem(32), px(8));
    var page = renderMain(div().styles(columns).children(div().styles(columns.item())));
    assertThat(page.css())
        .contains("flex-basis:clamp(0px, round(up, calc(32rem - 100%), 100%), 100%)");
  }
}
