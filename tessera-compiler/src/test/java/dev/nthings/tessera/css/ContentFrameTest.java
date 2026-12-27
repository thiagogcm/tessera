package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.css.ContentFrame.Edge.CONTENT;
import static dev.nthings.tessera.css.ContentFrame.Edge.FULL;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import org.junit.jupiter.api.Test;

class ContentFrameTest {
  @Test
  void namedEdgesCarryThroughBandsWithoutExtraMarkup() {
    var frame = Layout.frame(CssLength.ch(64), rem(72), Tokens.SPACE_4);
    var page =
        renderMain(
            div()
                .styles(frame)
                .rowGap(rem(2))
                .children(
                    div().styles(frame.content()),
                    div().styles(frame.wide()),
                    div().styles(frame.full()),
                    div().styles(frame.span(CONTENT, FULL)),
                    div().styles(frame.span(FULL, CONTENT)),
                    div().styles(frame.band()).child(div().styles(frame.content()))));
    assertThat(page.dom().select("main > div > div")).hasSize(6);
    assertThat(page.css())
        .contains(
            "display:grid",
            "grid-template-columns:[leading-start]",
            "64ch",
            "72rem",
            Tokens.SPACE_4.toCss(),
            "grid-column:copy-start / copy-end",
            "grid-column:before-start / after-end",
            "grid-column:leading-start / trailing-end",
            "grid-column:copy-start / trailing-end",
            "grid-column:leading-start / copy-end",
            "grid-template-columns:subgrid",
            "min-inline-size:0px",
            "column-gap:0px",
            "row-gap:2rem");
  }

  @Test
  void columnsInheritArbitraryParentSpans() {
    var tracks =
        NamedTracks.of("rail", px(160)).then("body", GridTrack.flexible()).then("notes", px(80));
    var page =
        renderMain(
            div()
                .grid()
                .gridColumns(tracks)
                .child(
                    div()
                        .subgridColumns(tracks.span("body", "notes"))
                        .child(div().gridColumn(tracks.track("notes")))));
    assertThat(page.css())
        .contains(
            "grid-template-columns:subgrid",
            "grid-column:body-start / notes-end",
            "grid-column:notes-start / notes-end");
  }

  @Test
  void rejectsAutoInsideArithmetic() {
    var auto = CssLength.auto();
    assertThatIllegalArgumentException().isThrownBy(() -> Layout.frame(auto, px(720), px(16)));
    assertThatIllegalArgumentException().isThrownBy(() -> Layout.frame(px(540), auto, px(16)));
    assertThatIllegalArgumentException().isThrownBy(() -> Layout.frame(px(540), px(720), auto));
  }
}
