package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.components.CodeBlock;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AuthoredCssTest {
  @Test
  void sharesTypedSlotsAndHandlesNestedRules() {
    var preset =
        new Declarations()
            .css("TEXT-BOX-TRIM", "trim-both")
            .css("opacity", "0.1")
            .css("padding-inline", "4px");
    var page =
        renderMain(
            div()
                .ps(CssLength.px(7))
                .styles(s -> s.mergeFrom(preset))
                .opacity(0.5)
                .css("text-box-trim", "trim-start")
                .on(State.HOVER, s -> s.css("text-box-edge", "cap alphabetic")));
    assertThat(page.ruleOf(page.element("main > div")))
        .contains(
            "opacity:0.5",
            "padding-inline:4px",
            "text-box-trim:trim-start",
            "&:hover:not(:where(:disabled)){text-box-edge:cap alphabetic}")
        .doesNotContain("opacity:0.1", "trim-both", "padding-inline-start");
  }

  @Test
  void keepsLiveValuesOutOfGeneratedRules() {
    var live =
        new Declarations()
            .css("zoom", "1.5")
            .customProperty(CustomProperty.named("n"), CssNumber.of(3));
    var shape = new Declarations();
    var values = new LinkedHashMap<String, String>();
    var names = new ArrayList<String>();
    live.writeLiveShape(shape, values, names::add);
    assertThat(shape.toCssBlockBody()).isEqualTo("zoom:var(--tl-zoom)");
    assertThat(names).containsExactly("--tl-zoom");
    assertThat(values).containsEntry("--tl-zoom", "1.5").containsEntry("--n", "3");
  }

  @Test
  void collectsVerbatimRulesInTheirScopeAndHashesTheirContent() {
    var first = ":scope img{mask-mode:alpha}/* } */";
    var last = ":scope img{mask-mode:luminance}";
    var page = renderMain(new Panel(first), new Panel(first), new Panel(last));
    assertThat(page.css()).containsOnlyOnce(first).containsOnlyOnce(last);
    var id = page.element("main > div:first-child").attr("data-scope");
    assertThat(page.css())
        .contains(
            "@scope ([data-scope=\""
                + id
                + "\"]) to (:scope [data-scope] > *){:scope{opacity:0.8}"
                + first
                + "@media (forced-colors: active){:scope img{mask:none}}");
  }

  @Test
  void supportsBuiltInComponents() {
    var page =
        renderMain(
            CodeBlock.of("x")
                .scopeStyles(scope ->
                    scope
                        .stylesheet(":scope pre{tab-size:3}")
                        .part(CodeBlock.PRE, s -> s.css("hyphens", "none"))));
    assertThat(page.scopeBody(page.element("pre")))
        .contains(":scope pre{tab-size:3}", "hyphens:none");
  }

  private record Panel(String rules) implements Scope {
    @Override
    public void configureScope(ScopeStyle scope) {
      scope
          .stylesheet(rules)
          .root(s -> s.opacity(0.8))
          .on(Media.FORCED_COLORS, q -> q.stylesheet(":scope img{mask:none}"));
    }

    @Override
    public TagElement expand(ViewContext context) {
      return div();
    }
  }

  @ParameterizedTest
  @ValueSource(
      strings = {" ", "1; color:red", "1!important", "calc(1px", "}", "/*", "'bad", "a\\", "a{b}"})
  void rejectsBrokenValues(String value) {
    assertThatIllegalArgumentException().isThrownBy(() -> div().css("zoom", value));
  }

  @Test
  void protectsTheSurroundingRule() {
    assertThatIllegalArgumentException().isThrownBy(() -> div().css("zoom:", "1"));
    assertThatIllegalArgumentException().isThrownBy(() -> div().css("--custom", "1"));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new ScopeStyle().stylesheet("} body{color:red}"));
    assertThatIllegalArgumentException().isThrownBy(() -> new ScopeStyle().stylesheet(":scope{"));
    assertThat(new Declarations().css("content", "'a;}'").toCssBlockBody())
        .isEqualTo("content:'a;}'");
  }
}
