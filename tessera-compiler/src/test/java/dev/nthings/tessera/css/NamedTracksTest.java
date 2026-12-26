package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class NamedTracksTest {
  @Test
  void emitsOneBracketPerBoundaryAndPlacesItemsOnBothAxes() {
    var columns =
        NamedTracks.of("identity", CssLength.pct(43))
            .then("bus", CssLength.pct(22))
            .then("projects", CssLength.pct(35));
    var rows = NamedTracks.of("body", GridTrack.repeat(3, GridTrack.flexible()));
    var page =
        renderMain(
            div()
                .grid()
                .gridColumns(columns)
                .gridRows(rows)
                .children(
                    div().gridColumn(columns.track("identity")),
                    div().gridRow(rows.track("body")).gridColumn(columns.span("bus", "projects"))));
    assertThat(page.css())
        .contains(
            "grid-template-columns:[identity-start] 43% [identity-end bus-start] 22% [bus-end projects-start] 35% [projects-end]",
            "grid-template-rows:[body-start] repeat(3, minmax(0px, 1fr)) [body-end]",
            "grid-column:identity-start / identity-end",
            "grid-column:bus-start / projects-end",
            "grid-row:body-start / body-end");
  }

  @Test
  void snapshotsTheInputAndKeepsPlacementStableAcrossRevisions() {
    var source = new ArrayList<>(List.of(new NamedTracks.Track("nav", Tokens.SPACE_4)));
    var original = new NamedTracks(source);
    source.clear();
    var extended = original.then("Nav", GridTrack.fr(2));
    assertThat(original.toCss()).isEqualTo("[nav-start] var(--space-4) [nav-end]");
    assertThat(original.track("nav")).isEqualTo(extended.track("nav"));
    assertThat(GridPlacement.at("Nav-start").toCss()).isEqualTo("Nav-start");
    assertThatIllegalArgumentException().isThrownBy(() -> original.track("Nav"));
    assertThatIllegalArgumentException().isThrownBy(() -> extended.span("Nav", "nav"));
    assertThatIllegalArgumentException().isThrownBy(() -> extended.span("nav", "unknown"));
    assertThatIllegalArgumentException().isThrownBy(() -> original.then("nav", GridTrack.fr(1)));
    assertThatIllegalArgumentException().isThrownBy(() -> new NamedTracks(List.of()));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "Span", "AUTO", "initial", "two words", "rail] 1fr [x", "1col"})
  void rejectsInvalidNames(String name) {
    assertThatIllegalArgumentException().isThrownBy(() -> NamedTracks.of(name, GridTrack.fr(1)));
    assertThatIllegalArgumentException().isThrownBy(() -> GridPlacement.at(name));
  }
}
