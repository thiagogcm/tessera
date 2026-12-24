package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import org.jsoup.nodes.Element;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Carousel")
class CarouselTest {

  @Test
  @DisplayName("is a focusable region named by its label that holds each slide in order")
  void trackIsFocusableRegion() {
    var page = renderMain(Carousel.of("Demo").slide(p().text("1")).slide(p().text("2")));

    var track = page.element("[role=region]");
    assertThat(track).hasAttribute("aria-label", "Demo").hasAttribute("tabindex", "0");
    assertThat(track.select("p")).extracting(Element::text).containsExactly("1", "2");
  }

  @Test
  @DisplayName("scroll buttons anchor to their own track, not to a name carousels would share")
  void scrollButtonsAnchorToTheirOwnTrack() {
    var page = renderMain(Carousel.of("Demo").slide(p().text("1")));

    assertThat(page.scopeBody(page.element("[role=region]")))
        .contains("position-anchor:auto")
        .doesNotContain("anchor-name");
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " "})
  @DisplayName("rejects a blank label, which would leave the region unnamed")
  void rejectsBlankLabel(String label) {
    assertThatIllegalArgumentException().isThrownBy(() -> Carousel.of(label));
  }
}
