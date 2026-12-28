package dev.nthings.tessera.css;

import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.Image;
import dev.nthings.tessera.core.ElementBlock;
import dev.nthings.tessera.page.PageDocument;
import org.junit.jupiter.api.Test;

class BlockCompositionTest {
  @Test
  void composesDocumentRulesInPlaceAndInQueries() {
    ScopeBlock base = s -> s.select("body", b -> b.fontWeight(450).opacity(0.8));
    var reading = base.andThen(s -> s.select("body", b -> b.fontWeight(650)));
    var css =
        Compiler.forPage()
            .withDocumentStyles(s -> s.styles(base).on(Media.MOTION_SAFE, reading))
            .compile(PageDocument.of("Home", main()))
            .css();
    assertThat(css)
        .containsSubsequence(
            "body{", "font-weight:450", Media.MOTION_SAFE.prelude(), "body{", "font-weight:650");
    assertThat(css).containsSubsequence("opacity:0.8", "opacity:0.8");
  }

  @Test
  void reusesElementSetupWithoutSharingTheElement() {
    ElementBlock base = img -> img.title("Photo").attr("data-source", "album");
    var cover = base.andThen(img -> img.title("Cover"));
    var page =
        renderMain(
            Image.of("/a.jpg", "A").dimensions(20, 20).element(cover),
            Image.of("/b.jpg", "B").dimensions(20, 20).element(base));
    assertThat(page.element("img:first-child"))
        .hasAttribute("title", "Cover")
        .hasAttribute("data-source", "album");
    assertThat(page.element("img:last-child")).hasAttribute("title", "Photo");
  }
}
