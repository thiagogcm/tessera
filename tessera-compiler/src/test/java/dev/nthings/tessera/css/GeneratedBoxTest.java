package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.img;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.support.Diagnostics;
import java.util.LinkedHashMap;
import org.junit.jupiter.api.Test;

class GeneratedBoxTest {
  @Test
  void combinesRulesAndKeepsHostConditionsOutsideSelectors() {
    var query = Container.unnamed(Container.Type.INLINE_SIZE).atLeast(CssLength.rem(40));
    var page =
        renderMain(
            div()
                .on(State.HOVER, h -> h.before(s -> s.opacity(1)))
                .on(query, wide -> wide.before(s -> s.opacity(0.8)))
                .before(s -> s.content(CssContent.empty()))
                .after(s -> s.content(CssContent.decorative("!")))
                .before(s -> s.opacity(0.4))
                .on(query, wide -> wide.after(s -> s.hidden())));
    assertThat(page.ruleOf(page.element("main > div")))
        .contains(
            "&::before{content:\"\";opacity:0.4}",
            "&::after{content:\"!\" / \"\"}",
            "&::before{opacity:0.8}&::after{display:none}",
            State.HOVER.prelude() + "{&::before{opacity:1}}");
  }

  @Test
  void keepsDecorationsInTheLiveStyleWithoutPlacingTheHost() {
    var preset =
        new Declarations()
            .styles(Layout.backdrop(s -> s.gridColumn(GridPlacement.at(1))))
            .styles(Layout.overlay(s -> s.on(Media.FORCED_COLORS, h -> h.hidden())));
    assertThat(preset.needsColumn()).isTrue();
    var shape = new Declarations();
    preset.writeLiveShape(shape, new LinkedHashMap<>(), _ -> {});
    var sink = new CssSink.Text();
    shape.writeBody(sink);
    assertThat(sink.toString())
        .contains(
            "&::before",
            "&::after",
            "z-index:-1",
            "z-index:1",
            "pointer-events:none",
            "isolation:var(--tl-isolation)",
            "@media (forced-colors: active)");
  }

  @Test
  void decorationsFollowTheHostCornersUnlessPaintSetsThem() {
    var host = div().rounded(CssLength.px(24)).styles(Layout.backdrop(s -> s.opacity(0.5)));
    var tighter = div().styles(Layout.overlay(s -> s.rounded(CssLength.px(8))));
    var page = renderMain(host, tighter);
    assertThat(page.ruleOf(page.element("main > div:first-child")))
        .contains("border-radius:inherit");
    assertThat(page.ruleOf(page.element("main > div:last-child")))
        .contains("border-radius:8px")
        .doesNotContain("inherit");
  }

  @Test
  void reportsGeneratedBoxesOnImages() {
    var overlaid = photo().styles(Layout.overlay(s -> s.opacity(0.5)));
    var hovered = photo().on(State.HOVER, h -> h.before(s -> s.content(CssContent.empty())));
    assertThat(Diagnostics.rules(() -> renderMain(overlaid, hovered)))
        .containsExactly("image-generated-box", "image-generated-box");
    var wrapped = div().styles(Layout.overlay(s -> s.opacity(0.5))).child(photo());
    assertThat(renderMain(wrapped).elements("img")).hasSize(1);
  }

  private static TagElement photo() {
    return img("/harbor.jpg", "Harbor").dimensions(4, 3);
  }

  @Test
  void rejectsSelectorsNestedInsideGeneratedBoxesEvenWhenMerged() {
    var hover = new Declarations().on(State.HOVER, s -> s.opacity(1));
    assertThatIllegalArgumentException().isThrownBy(() -> div().before(s -> s.mergeFrom(hover)));
    assertThatIllegalArgumentException()
        .isThrownBy(
            () -> div().after(s -> s.on(Media.FORCED_COLORS, m -> m.after(h -> h.hidden()))));
  }

  @Test
  void rejectsThemesThatFollowTheReaderInsideGeneratedBoxes() {
    var themed = new Declarations().theme(Theme.defaults());
    assertThatIllegalArgumentException()
        .isThrownBy(() -> div().before(s -> s.theme(Theme.defaults())));
    assertThatIllegalArgumentException().isThrownBy(() -> div().before(s -> s.mergeFrom(themed)));

    var dark = Theme.defaults().withColorScheme(ColorScheme.DARK);
    assertThat(renderMain(div().before(s -> s.theme(dark))).css()).contains("color-scheme:dark");
  }
}
