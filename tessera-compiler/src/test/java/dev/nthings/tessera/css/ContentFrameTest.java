package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.css.ContentFrame.Edge.CONTENT;
import static dev.nthings.tessera.css.ContentFrame.Edge.FULL;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Content frame")
class ContentFrameTest {
  @Test
  @DisplayName("children pick their edges by name, and bands carry the edges to their children")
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
    var room = "calc(100% - (clamp(0px, var(--space-4), 25%) * 2))";
    var margin = "max(0px, calc((min(72rem, " + room + ") - max(0px, 64ch)) / 2))";
    assertThat(page.ruleOf(page.element("main > div")))
        .isEqualTo(
            "display:grid;grid-template-columns:[leading-start] minmax(0px, 1fr)"
                + (" [leading-end before-start] " + margin)
                + (" [before-end copy-start] clamp(0px, 64ch, " + room + ")")
                + (" [copy-end after-start] " + margin)
                + " [after-end trailing-start] minmax(0px, 1fr) [trailing-end]"
                + ";row-gap:2rem;column-gap:0px;min-inline-size:0px");
    assertThat(page.elements("main > div > div"))
        .extracting(page::ruleOf)
        .containsExactly(
            "grid-column:copy-start / copy-end;min-inline-size:0px",
            "grid-column:before-start / after-end;min-inline-size:0px",
            "grid-column:leading-start / trailing-end;min-inline-size:0px",
            "grid-column:copy-start / trailing-end;min-inline-size:0px",
            "grid-column:leading-start / copy-end;min-inline-size:0px",
            "display:grid;grid-template-columns:subgrid;"
                + "grid-column:leading-start / trailing-end;column-gap:0px;min-inline-size:0px");
    assertThat(page.ruleOf(page.element("main > div > div > div")))
        .isEqualTo("grid-column:copy-start / copy-end;min-inline-size:0px");
  }

  @Test
  @DisplayName("a subgrid places its children on the lines of the grid above it")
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
    assertThat(page.ruleOf(page.element("main > div > div")))
        .isEqualTo("display:grid;grid-template-columns:subgrid;grid-column:body-start / notes-end");
    assertThat(page.ruleOf(page.element("main > div > div > div")))
        .isEqualTo("grid-column:notes-start / notes-end");
  }

  @Test
  @DisplayName("auto cannot size a frame, because the frame computes with its lengths")
  void rejectsAutoInsideArithmetic() {
    var auto = CssLength.auto();
    assertThatIllegalArgumentException().isThrownBy(() -> Layout.frame(auto, px(720), px(16)));
    assertThatIllegalArgumentException().isThrownBy(() -> Layout.frame(px(540), auto, px(16)));
    assertThatIllegalArgumentException().isThrownBy(() -> Layout.frame(px(540), px(720), auto));
  }
}
