package dev.nthings.tessera.document.components;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.RenderedPage.renderDocumentMain;

import dev.nthings.tessera.components.CodeBlock;
import dev.nthings.tessera.css.CssLength;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.Test;

class CodeControlsTest {
  @Test
  void copyUsesNormalizedSourceAndKeepsAnnotationsOutOfThePayload() {
    var block = CodeBlock.of("a\r\n\r \n\t<&\"</script>\n").plain().annotate(0, 1, a("/"));
    var expected = "a\n\n \n\t<&\"</script>\n";
    assertThat(block.source()).isEqualTo(expected);
    var page = renderDocumentMain(CodeControls.of(block).copyButton(), block);
    var copy = page.element(".code-header button");
    assertThat(copy).hasAttribute("data-tessera-copy", expected);
    assertThat(page.elements("button")).hasSize(1);
    assertThat(page.target(copy, "aria-controls").select(".code-line"))
        .extracting(Element::wholeText)
        .containsExactly("a", "", " ", "\t<&\"</script>", "");
    assertThat(page.elements("pre a")).hasSize(2);
  }

  @Test
  void wrapOnlyKeepsTheScopedStylesAndHasIndependentTargets() {
    var block =
        CodeBlock.ofLines("a\r\nb", " ", "")
            .wrapped()
            .scopeStyles(s -> s.part(CodeBlock.TOOLBAR, t -> t.gap(CssLength.px(17))));
    assertThat(block.source()).isEqualTo("a\nb\n \n");
    var controls = CodeControls.of(block).wrapButton().separateToolbar();
    var page = renderDocumentMain(controls, controls);
    assertThat(page.elements("[data-tessera-copy], .code-header")).isEmpty();
    assertThat(page.css()).contains("gap:17px");
    assertThat(page.element(".code-toolbar").className()).doesNotContain("u-");
    var buttons = page.elements("button");
    assertThat(buttons).hasSize(2);
    for (var button : buttons) {
      assertThat(button).hasAttribute("aria-pressed", "true");
      assertThat(page.target(button, "aria-controls"))
          .isSameAs(button.parent().nextElementSibling());
    }
    assertThat(page.elements("script[type=module]")).hasSize(1);
  }

  @Test
  void noControlsAddsNoScriptOrExtraMarkup() {
    var block = CodeBlock.of("x");
    var page = renderDocumentMain(CodeControls.of(block));
    assertThat(page.element("code").text()).isEqualTo("x");
    assertThat(page.elements("button,script[type=module]")).isEmpty();
  }
}
