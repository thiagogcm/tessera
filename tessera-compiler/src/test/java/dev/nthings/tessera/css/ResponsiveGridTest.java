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
import org.junit.jupiter.api.Test;

class ResponsiveGridTest {
  private enum View {
    NARROW,
    WIDE
  }

  private static final Breakpoints<View> SIZES =
      Breakpoints.of(Container.named("guide", Container.Type.INLINE_SIZE), View.NARROW)
          .at(px(640), View.WIDE);

  @Test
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
    assertThat(page.dom().select("main > div > div > div")).hasSize(3);
    assertThat(page.css())
        .contains(
            "grid-template-areas:\"body\" \"footer\"",
            "grid-template-columns:repeat(1, minmax(0px, 1fr))",
            "grid-template-rows:repeat(2, auto)",
            "grid-template-areas:\"rail body body\" \"rail footer footer\"",
            "grid-template-columns:160px repeat(2, minmax(0px, 1fr))",
            "grid-template-rows:minmax(0px, 1fr) 80px",
            "grid-column:rail-start / rail-end",
            "grid-row:rail-start / rail-end",
            "display:flex",
            "@container guide (inline-size < 640px){display:none}");
    assertThatIllegalArgumentException().isThrownBy(() -> grid.area("Rail"));
  }

  @Test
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
  void checksExpandedTrackCountsAndRejectsUnknownCounts() {
    var map = GridTemplate.of("a b c d");
    assertThat(map.columns(repeat(2, px(48), flexible()))).isNotSameAs(map);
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
  void rejectsMinmaxBoundsThatCssDrops() {
    assertThatIllegalArgumentException().isThrownBy(() -> GridTrack.minmax(px(0), flexible()));
    assertThatIllegalArgumentException().isThrownBy(() -> GridTrack.minmax(flexible(), px(80)));
    assertThatIllegalArgumentException().isThrownBy(() -> GridTrack.minmax(fr(1), px(80)));
    assertThat(GridTrack.minmax(px(80), fr(1)).toCss()).isEqualTo("minmax(80px, 1fr)");
  }

  @Test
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
