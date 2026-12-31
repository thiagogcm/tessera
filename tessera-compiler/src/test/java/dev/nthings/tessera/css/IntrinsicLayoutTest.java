package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Intrinsic layouts")
class IntrinsicLayoutTest {
  @Test
  @DisplayName("layouts compose on one element and later declarations override them")
  void composesOnExistingBoxesWithLocalOverrides() {
    var page =
        renderMain(
            div()
                .styles(Layout.center(rem(42)))
                .styles(Layout.stack(px(37)))
                .gap(Tokens.SPACE_3)
                .children(div().styles(Layout.cluster(px(8)))));
    assertThat(page.ruleOf(page.element("main > div")))
        .isEqualTo(
            "display:flex;flex-direction:column;gap:var(--space-3);inline-size:100%;"
                + "max-inline-size:42rem;margin-inline:auto");
    assertThat(page.ruleOf(page.element("main > div > div")))
        .isEqualTo("display:flex;flex-direction:row;flex-wrap:wrap;align-items:center;gap:8px");
  }

  @Test
  @DisplayName("a sidebar wraps once both columns and their gap no longer fit")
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
    assertThat(page.ruleOf(page.element("main > div")))
        .isEqualTo("display:flex;flex-direction:row;flex-wrap:wrap;gap:var(--space-2)");
    assertThat(page.ruleOf(page.element("main > div > div:first-child")))
        .isEqualTo(
            "flex-basis:max(24rem, calc((100% - 12rem) - var(--space-2)));"
                + "flex-grow:1;flex-shrink:1;min-inline-size:0px");
    assertThat(page.ruleOf(page.element("main > div > div:last-child")))
        .isEqualTo("flex-basis:12rem;flex-grow:1;flex-shrink:1;min-inline-size:0px");
  }

  @Test
  @DisplayName("a switcher turns every column into a full row at the same container width")
  void switcherUsesContainerWidthsAsTheRoundingStep() {
    var columns = Layout.switcher(rem(32), px(8));
    var page = renderMain(div().styles(columns).children(div().styles(columns.item())));
    assertThat(page.ruleOf(page.element("main > div")))
        .isEqualTo("display:flex;flex-direction:row;flex-wrap:wrap;gap:8px");
    assertThat(page.ruleOf(page.element("main > div > div")))
        .isEqualTo(
            "flex-basis:clamp(0px, round(up, calc(32rem - 100%), 100%), 100%);"
                + "flex-grow:1;flex-shrink:1;min-inline-size:0px");
  }
}
