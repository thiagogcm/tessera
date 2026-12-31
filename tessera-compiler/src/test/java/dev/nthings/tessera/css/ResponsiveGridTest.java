package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.GridTrack.flexible;
import static dev.nthings.tessera.css.GridTrack.fr;
import static dev.nthings.tessera.css.GridTrack.repeat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.components.Card;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Responsive grid")
class ResponsiveGridTest {
  private enum View {
    NARROW,
    WIDE
  }

  private static final Breakpoints<View> SIZES =
      Breakpoints.of(Container.named("guide", Container.Type.INLINE_SIZE), View.NARROW)
          .at(px(640), View.WIDE);

  @Test
  @DisplayName("each view sizes and places one set of children, and hides those it omits")
  void sizesAndReflowsOneSetOfChildren() {
    var grid =
        ResponsiveGrid.of(
            SIZES,
            mode ->
                switch (mode) {
                  case NARROW -> GridTemplate.of("body", "footer").omit("rail");
                  case WIDE ->
                      GridTemplate.of("rail body body", "rail footer footer")
                          .columns(px(160), repeat(2, flexible()))
                          .rows(flexible(), px(80));
                });
    var page =
        renderMain(
            div()
                .container(SIZES.container())
                .child(
                    div()
                        .styles(grid)
                        .children(
                            div().styles(grid.area("body")),
                            div().flex().styles(grid.area("rail")),
                            div().styles(grid.area("footer")))));
    assertThat(page.ruleOf(page.element("main > div > div")))
        .isEqualTo(
            "@container guide (inline-size < 640px){display:grid;"
                + "grid-template-columns:repeat(1, minmax(0px, 1fr));"
                + "grid-template-rows:repeat(2, auto);"
                + "grid-template-areas:\"body\" \"footer\"}"
                + "@container guide (inline-size >= 640px){display:grid;"
                + "grid-template-columns:160px repeat(2, minmax(0px, 1fr));"
                + "grid-template-rows:minmax(0px, 1fr) 80px;"
                + "grid-template-areas:\"rail body body\" \"rail footer footer\"}");
    assertThat(page.elements("main > div > div > div"))
        .extracting(page::ruleOf)
        .containsExactly(
            "grid-column:body-start / body-end;grid-row:body-start / body-end",
            "display:flex;grid-column:rail-start / rail-end;grid-row:rail-start / rail-end;"
                + "@container guide (inline-size < 640px){display:none}",
            "grid-column:footer-start / footer-end;grid-row:footer-start / footer-end");
    assertThatIllegalArgumentException().isThrownBy(() -> grid.area("Rail"));
  }

  @Test
  @DisplayName("a view must place or explicitly omit every area of the other views")
  void checksEveryOmissionAgainstTheOtherLayouts() {
    var body = GridTemplate.of("body");
    var wide = GridTemplate.of("rail body");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> ResponsiveGrid.of(SIZES, mode -> mode == View.NARROW ? body : wide))
        .withMessageContaining("NARROW")
        .withMessageContaining("rail");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> ResponsiveGrid.of(SIZES, mode -> body.omit("typo")))
        .withMessageContaining("typo");
    assertThatIllegalArgumentException().isThrownBy(() -> body.omit("body"));
    assertThatIllegalArgumentException().isThrownBy(() -> body.omit("rail").omit("rail"));
    assertThatIllegalArgumentException().isThrownBy(() -> body.omit("."));
  }

  @Test
  @DisplayName("the tracks of a template must add up to its rows and columns")
  void checksExpandedTrackCountsAndRejectsUnknownCounts() {
    var map = GridTemplate.of("a b c d");
    assertThatIllegalArgumentException().isThrownBy(() -> map.columns(flexible()));
    assertThatIllegalArgumentException().isThrownBy(() -> map.rows(repeat(2, flexible())));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> map.columns(repeat(Integer.MAX_VALUE, px(1), px(2))));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> map.rows(TrackList.subgrid().tracks().getFirst()));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> map.rows(TrackList.autoFit(px(48)).tracks().getFirst()));
    assertThatIllegalArgumentException().isThrownBy(() -> repeat(2, repeat(2, flexible())));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> GridTrack.minmax(px(0), repeat(2, flexible())));
  }

  @Test
  @DisplayName("rejects flexible minimums, which browsers drop with the whole declaration")
  void rejectsMinmaxBoundsThatCssDrops() {
    assertThatIllegalArgumentException().isThrownBy(() -> GridTrack.minmax(px(0), flexible()));
    assertThatIllegalArgumentException().isThrownBy(() -> GridTrack.minmax(flexible(), px(80)));
    assertThatIllegalArgumentException().isThrownBy(() -> GridTrack.minmax(fr(1), px(80)));
    assertThat(GridTrack.minmax(px(80), fr(1)).toCss()).isEqualTo("minmax(80px, 1fr)");
  }

  @Test
  @DisplayName("an omitted component stays hidden even if it sets its own display")
  void placesComponentsAndKeepsThemHiddenAfterTheirOwnDisplayStyles() {
    var grid =
        ResponsiveGrid.of(
            SIZES,
            mode ->
                switch (mode) {
                  case NARROW -> GridTemplate.of("body").omit("rail");
                  case WIDE -> GridTemplate.of("body rail");
                });
    var page =
        renderMain(
            div()
                .container(SIZES.container())
                .child(
                    div()
                        .styles(grid)
                        .children(
                            div().responsive(SIZES, (_, s) -> s.flex()).styles(grid.area("body")),
                            Card.of("More stories")
                                .scopeStyles(s ->
                                    s.root(root ->
                                        root.responsive(SIZES, (_, r) -> r.flex())
                                            .styles(grid.area("rail")))))));
    var card = page.scopeBody(page.element("[data-scope]"));
    assertThat(card).contains("grid-column:rail-start / rail-end");
    assertThat(card.lastIndexOf("@container guide (inline-size < 640px){display:none}"))
        .isGreaterThan(card.lastIndexOf("@container guide (inline-size < 640px){display:flex}"));
  }
}
