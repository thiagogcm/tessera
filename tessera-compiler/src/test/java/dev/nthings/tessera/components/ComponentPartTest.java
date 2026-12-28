package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.h2;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.ScopeStyle;
import org.junit.jupiter.api.Test;

class ComponentPartTest {
  private record Notice(String title, ComponentStyle.Block<Notice> styles) implements Scope {
    static final ComponentPart<Notice> TITLE = ComponentPart.of(Notice.class, ":scope > h2");

    @Override
    public TagElement expand(ViewContext context) {
      return div(h2(title));
    }

    @Override
    public void configureScope(ScopeStyle scope) {
      ComponentStyle.of(Notice.class, scope).part(TITLE, s -> s.fontWeight(600)).styles(styles);
    }
  }

  @Test
  void callerRulesExtendTheSameScopeAndStayLocalToTheInstance() {
    var normal = new Notice("Default", _ -> {});
    var loud =
        new Notice(
            "Loud",
            s ->
                s.part(Notice.TITLE, title -> title.fontWeight(800))
                    .on(
                        Media.FORCED_COLORS,
                        m -> m.part(Notice.TITLE, title -> title.underline())));

    var page = renderMain(normal, loud);
    assertThat(page.scopeBody(page.element("h2:contains(Default)")))
        .contains("font-weight:600")
        .doesNotContain("underline", "font-weight:800");
    assertThat(page.scopeBody(page.element("h2:contains(Loud)")))
        .contains("font-weight:800", "forced-colors", "underline")
        .doesNotContain("font-weight:600");
  }

  @Test
  void refusesAnEmptySelector() {
    assertThatIllegalArgumentException().isThrownBy(() -> ComponentPart.of(Notice.class, " "));
  }
}
