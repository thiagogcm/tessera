package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class OpenTypeTest {
  @Test
  void setsAndReplacesWholeLists() {
    var page =
        renderMain(
            div()
                .opticalSizing(OpticalSizing.NONE)
                .fontAxes(new OpenType.Axis("wdth", 90))
                .fontAxes(new OpenType.Axis("GRAD", -12.5), new OpenType.Axis("opsz", 32))
                .fontFeatures(new OpenType.Feature("liga", 0), new OpenType.Feature("cv02", 3)));
    assertThat(page.ruleOf(page.element("main > div")))
        .contains(
            "font-optical-sizing:none",
            "font-variation-settings:\"GRAD\" -12.5, \"opsz\" 32",
            "font-feature-settings:\"liga\" 0, \"cv02\" 3")
        .doesNotContain("wdth");
  }

  @Test
  void quotesPrintableTagsAndRejectsInvalidCoordinates() {
    assertThat(new OpenType.Feature("a\"bc", 1).toCss()).isEqualTo("\"a\\22 bc\" 1");
    assertThatIllegalArgumentException().isThrownBy(() -> new OpenType.Feature("liga", -1));
    assertThatIllegalArgumentException().isThrownBy(() -> new OpenType.Axis("opsz", Double.NaN));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new OpenType.Axis("opsz", Double.POSITIVE_INFINITY));
  }

  @Test
  void transitionsAxes() {
    var page =
        renderMain(
            div()
                .transition(
                    Transition.of(
                        CssDuration.ms(150), Easing.ease(), Animatable.FONT_VARIATION_SETTINGS)));
    assertThat(page.ruleOf(page.element("main > div")))
        .contains("transition-property:font-variation-settings");
  }

  @ParameterizedTest
  @ValueSource(strings = {"abc", "abcde", "abc\n", "abcé"})
  void validatesTags(String tag) {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new OpenType.Axis(tag, 1))
        .withMessageContaining("'" + tag + "'");
    assertThatIllegalArgumentException().isThrownBy(() -> new OpenType.Feature(tag, 1));
  }
}
