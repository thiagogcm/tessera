package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.support.Snapshots;
import org.junit.jupiter.api.Test;

class ScopedComponentTest {
  private static final class StatusNote extends ScopedComponent<StatusNote> {
    static final ComponentPart<StatusNote> TEXT =
        ComponentPart.of(StatusNote.class, ":scope > span");

    @Override
    public StatusNote self() {
      return this;
    }

    @Override
    protected TagElement buildHost(ViewContext context) {
      return div(span("Ready").id(ElementRef.scoped("status")));
    }

    @Override
    protected void defaultStyles(ComponentStyle<StatusNote> styles) {
      styles.root(s -> s.flex()).part(TEXT, s -> s.fontWeight(450));
    }
  }

  @Test
  void keepsDefaultPresentationSeparateFromOverridesAndScopedMarkup() {
    var bold = StatusNote.TEXT.styles(t -> t.fontWeight(700));
    var styled = new StatusNote().scopeId("first").scopeStyles(bold);
    var bare =
        new StatusNote()
            .scopeStyles(bold)
            .unstyled()
            .scopeId("second")
            .scopeStyles(StatusNote.TEXT.styles(t -> t.fontWeight(750)));
    var page = renderMain(styled, bare);
    assertThat(page.scopeBody(page.element("#first--status")))
        .contains("display:flex", "font-weight:700")
        .doesNotContain("font-weight:450");
    assertThat(page.scopeBody(page.element("#second--status")))
        .contains("font-weight:750")
        .doesNotContain("display:flex", "font-weight:700");
    assertThat(page.element("#second--status")).hasText("Ready");
  }

  @Test
  void repeatedInstancesShareCssAndKeepIndependentIdsInBothBackends() {
    var note = new StatusNote();
    var group = div(note, note);
    var page = renderMain(group);
    assertThat(page.css()).containsOnlyOnce("font-weight:450");
    var live = Snapshots.render(group);
    assertThat(live.ids()).contains("status-note-1--status", "status-note-2--status");
    assertThat(String.join("", Snapshots.styleRules(live))).containsOnlyOnce("font-weight:450");
  }
}
