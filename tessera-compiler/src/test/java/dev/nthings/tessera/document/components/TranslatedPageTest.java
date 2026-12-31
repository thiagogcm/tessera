package dev.nthings.tessera.document.components;

import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.components.Carousel;
import dev.nthings.tessera.components.CodeBlock;
import dev.nthings.tessera.components.Heading;
import dev.nthings.tessera.components.SearchPalette;
import dev.nthings.tessera.core.ElementRef;
import java.util.List;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("The texts that components add, on a page in another language")
class TranslatedPageTest {

  @Test
  @DisplayName("every footnote link is named by the list, wherever it is placed")
  void namesFootnoteLinks() {
    var note = Footnote.of("Fonte: IBGE.");
    var list =
        Footnotes.of()
            .title("Notas")
            .referenceLabels(number -> "Nota " + number)
            .backlinkLabels(
                (number, occurrence) -> "Voltar à referência " + number + "." + occurrence);
    var text = p().text("População").children(note.reference(), note.reference());

    for (var rendered : List.of(renderMain(list, text), renderMain(text, list))) {
      assertThat(rendered.elements("a[role=doc-noteref]"))
          .extracting(link -> link.attr("aria-label"))
          .containsExactly("Nota 1", "Nota 1");
      assertThat(rendered.elements("a[role=doc-backlink]"))
          .extracting(link -> link.attr("aria-label"))
          .containsExactly("Voltar à referência 1.1", "Voltar à referência 1.2");
    }
  }

  @Test
  @DisplayName("controls and landmarks take the names their author gives")
  void namesControls() {
    var carousel = Carousel.of("Fotos").controlLabels("Foto anterior", "Próxima foto", "Foto");
    var palette =
        SearchPalette.of()
            .label("Busca")
            .inputLabel("Termo")
            .resultsLabel("Páginas")
            .closeLabel("Esc, fechar a busca")
            .item("Guias", "https://example.com/", "Início");
    var page =
        renderMain(
            Heading.of(2, "Instalação")
                .id(ElementRef.page("instalacao"))
                .permalink("Link para Instalação"),
            CodeControls.of(CodeBlock.of("x"))
                .copyButton(copy -> copy.label("Copiar").copiedLabel("Copiado"))
                .wrapButton("Quebrar linhas"),
            carousel.slide(p("1")),
            Carousel.of("Mapas")
                .controlLabels("Mapa anterior", "Próximo mapa", "Mapa")
                .slide(p("2")),
            carousel.previousButton(),
            palette);

    assertThat(page.element("h2 a")).hasAttribute("aria-label", "Link para Instalação");
    assertThat(page.elements(".code-toolbar button"))
        .extracting(Element::text)
        .containsExactly("Quebrar linhas", "Copiar");
    assertThat(page.element("[data-tessera-copy]")).hasAttribute("data-copied-label", "Copiado");
    assertThat(page.css()).contains("Próximo mapa", "\"Mapa \"").doesNotContain("Next slide");
    assertThat(page.element("button[command=--tessera-carousel-prev]"))
        .hasAttribute("aria-label", "Foto anterior");
    assertThat(page.element("dialog")).hasAttribute("aria-label", "Busca");
    assertThat(page.element("dialog input")).hasAttribute("aria-label", "Termo");
    assertThat(page.element("dialog [role=region]")).hasAttribute("aria-label", "Páginas");
    assertThat(page.element("dialog button[command=close]"))
        .hasAttribute("aria-label", "Esc, fechar a busca");
  }
}
