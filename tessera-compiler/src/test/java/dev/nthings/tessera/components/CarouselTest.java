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

  @Test
  @DisplayName("external buttons target the track with custom commands and suppress overlay arrows")
  void externalControlsWireInvokerCommands() {
    var carousel = Carousel.of("Results").scopeId("results").slide(p("1")).slide(p("2"));
    var page = renderMain(carousel.previousButton(), carousel.nextButton(), carousel);

    var track = page.element("[role=region]");
    assertThat(track).hasAttribute("data-tessera-carousel");
    var buttons = page.elements("main > button");
    assertThat(buttons).hasSize(2);
    assertThat(buttons.getFirst()).hasAttribute("command", "--tessera-carousel-prev");
    assertThat(buttons.getLast()).hasAttribute("command", "--tessera-carousel-next");
    assertThat(page.target(buttons.getFirst(), "commandfor")).isSameAs(track);
    assertThat(page.target(buttons.getLast(), "commandfor")).isSameAs(track);
    assertThat(page.scopeBody(track)).doesNotContain("::scroll-button");
    assertThat(page.elements("script[type=module]")).hasSize(1);
  }
}
