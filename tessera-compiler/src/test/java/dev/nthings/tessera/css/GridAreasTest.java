package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GridAreasTest {
  @Test
  void reflowsOneSetOfChildrenInsideAContainer() {
    var frame = Container.named("article", Container.Type.INLINE_SIZE);
    var rows = new String[] {"  rail   story story ", "rail   .  note"};
    var wide = GridAreas.of(rows);
    rows[0] = "edited";
    var narrow = wide.reflow("rail", "story", "note");
    var page =
        renderMain(
            div()
                .container(frame)
                .child(
                    div()
                        .grid()
                        .gridAreas(wide)
                        .on(frame.below(CssLength.rem(32)), s -> s.gridAreas(narrow))
                        .children(
                            div().styles(wide.area("rail")),
                            div().styles(wide.area("story")),
                            div().styles(wide.area("note")))));
    assertThat(page.dom().select("main > div > div > div")).hasSize(3);
    assertThat(page.css())
        .contains(
            "grid-template-areas:\"rail story story\" \"rail . note\"",
            "@container article (inline-size < 32rem)",
            "grid-template-areas:\"rail\" \"story\" \"note\"",
            "grid-row:rail-start / rail-end",
            "grid-column:story-start / story-end");
  }

  @Test
  void rejectsInvalidMapsAndStalePlacements() {
    var map = GridAreas.of("x x", "y .");
    assertThatIllegalArgumentException().isThrownBy(() -> GridAreas.of());
    assertThatIllegalArgumentException().isThrownBy(() -> GridAreas.of("x", "y z"));
    assertThatIllegalArgumentException().isThrownBy(() -> GridAreas.of("x x", ". x"));
    assertThatIllegalArgumentException().isThrownBy(() -> GridAreas.of("x", "y", "x"));
    assertThatIllegalArgumentException().isThrownBy(() -> map.area("X"));
    assertThatIllegalArgumentException().isThrownBy(() -> map.area("."));
    assertThatIllegalArgumentException().isThrownBy(() -> map.reflow("x"));
    assertThatIllegalArgumentException().isThrownBy(() -> map.reflow("x y z"));
    assertThatIllegalArgumentException().isThrownBy(() -> map.reflow("x Y"));
  }

  @ParameterizedTest
  @ValueSource(strings = {" ", "x . x", "a ..", "span", "auto", "inherit", "x\";color:red", "x/y"})
  void rejectsInvalidRows(String row) {
    assertThatIllegalArgumentException().isThrownBy(() -> GridAreas.of(row));
  }
}
