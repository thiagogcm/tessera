package dev.nthings.tessera.page;

import static dev.nthings.tessera.core.Elements.button;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.el;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.pre;
import static dev.nthings.tessera.document.Documents.deferred;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatThrownBy;
import static dev.nthings.tessera.support.RenderedPage.render;
import static dev.nthings.tessera.support.RenderedPage.renderMain;
import static dev.nthings.tessera.support.SiteFixtures.widget;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.ContentTabs;
import dev.nthings.tessera.core.Command;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.core.PopoverMode;
import dev.nthings.tessera.core.StateKey;
import dev.nthings.tessera.css.CssImage;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.DesignToken;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.support.Json;
import dev.nthings.tessera.support.RenderedPage;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.owasp.encoder.Encode;

@DisplayName("Page output")
class PageOutputTest {
  @Nested
  @DisplayName("Head")
  class Head {
    @Test
    @DisplayName("the description and canonical URL are emitted in the head, encoded")
    void emitsDescriptionAndCanonicalUrl() {
      var page =
          RenderedPage.of(
              PageDocument.of("Guide", main(p("Hi")))
                  .withDescription("Q&A <draft> \"notes\"")
                  .withSeo(
                      SeoMetadata.defaults()
                          .withCanonicalUrl(URI.create("https://tessera.dev/guide/?v=1"))));

      assertThat(page.element("head > meta[name=description]"))
          .hasAttribute("content", "Q&A <draft> \"notes\"");
      assertThat(page.element("head > link[rel=canonical]"))
          .hasAttribute("href", "https://tessera.dev/guide/?v=1");
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
          "/guide/",
          "ftp://tessera.dev/",
          "https:///guide",
          "https://tessera.dev/#top",
          "https://user:secret@tessera.dev/"
        })
    @DisplayName("a canonical URL must be an absolute http(s) URL without user info or a fragment")
    void rejectsNonAbsoluteCanonicalUrls(String url) {
      var doc = PageDocument.of("Guide", main(p("Hi")));

      assertThatIllegalArgumentException()
          .isThrownBy(() -> doc.withSeo(SeoMetadata.defaults().withCanonicalUrl(URI.create(url))));
    }

    @Test
    @DisplayName("a blank description is rejected")
    void rejectsBlankDescription() {
      var doc = PageDocument.of("Guide", main(p("Hi")));

      assertThatIllegalArgumentException().isThrownBy(() -> doc.withDescription(" \n"));
    }

    @Test
    @DisplayName("the page language is declared on the root element")
    void declaresTheLanguage() {
      var doc =
          PageDocument.of("Localized", main(p("Hi"))).withLang(Locale.forLanguageTag("pt-BR"));

      assertThat(RenderedPage.of(doc).element("html")).hasAttribute("lang", "pt-BR");
    }

    @Test
    @DisplayName("head content and end sections may register each other in either order")
    void headContentAndEndSectionsMayRegisterEachOther() {
      var sectionOwner = StateKey.of("section", Object.class, Object::new);
      var headOwner = StateKey.of("head", Object.class, Object::new);
      DocumentComponent head =
          context -> {
            context.atDocumentEnd(
                sectionOwner,
                end -> {
                  end.contributeHead(el(HtmlTag.META).attr("name", "from-section"));
                  return p().attr("data-from-head", "").text("End section");
                });
            return el(HtmlTag.META).attr("name", "from-head");
          };
      DocumentComponent body =
          context -> {
            context.contributeHead(head);
            context.atDocumentEnd(headOwner, _ -> Elements.empty());
            return main().child(p().text("Body"));
          };

      var rendered = RenderedPage.of(PageDocument.of("Order", body));

      assertThat(rendered.elements("head > meta[name=from-head]")).hasSize(1);
      assertThat(rendered.elements("head > meta[name=from-section]")).hasSize(1);
      assertThat(rendered.elements("body > p[data-from-head]")).hasSize(1);
    }
  }

  @Nested
  @DisplayName("Stylesheet")
  class Stylesheet {
    @Test
    @DisplayName("inline output embeds the stylesheet and publishes nothing")
    void inlineOutputEmbedsTheStylesheet() {
      var page = render(main().p(CssLength.rem(2)).text("Hello"));

      assertThat(page.compiled().assets()).isEmpty();
      assertThat(page.elements("link[rel=stylesheet]")).isEmpty();
      assertThat(page.element("head > style").data()).contains(page.css());
    }

    @Test
    @DisplayName("one document holds its font, and once an image that several styles share")
    void inlineOutputHoldsAssets() {
      var paper = Asset.of("/paper.png", "paper".getBytes(StandardCharsets.UTF_8));
      var inter = Asset.of("/inter.woff2", "inter".getBytes(StandardCharsets.UTF_8));
      var texture = new DesignToken.Image("texture", CssImage.none());
      var face = "@font-face { font-family: Inter; src: url(" + inter.dataUrl() + ") }";
      var compiled =
          Compiler.forPage()
              .withTheme(Theme.defaults().with(texture, CssImage.url(paper.dataUrl())))
              .withDocumentStyles(sheet -> sheet.stylesheet(face))
              .compile(
                  PageDocument.of(
                      "Paper",
                      main(
                          div().backgroundImage(texture),
                          div().p(CssLength.rem(1)).backgroundImage(texture))));

      assertThat(compiled.assets()).isEmpty();
      assertThat(compiled.html())
          .containsOnlyOnce("cGFwZXI=")
          .contains("src: url(data:font/woff2;base64,aW50ZXI=)");
    }

    @Test
    @DisplayName("authored CSS cannot close the inline style element early")
    void inlineStylesheetStaysInsideOneStyleElement() {
      var css = "p::before { content: \"</STYLE><script>alert(1)</script>\"; }";
      var compiled =
          Compiler.forPage()
              .withDocumentStyles(sheet -> sheet.stylesheet(css))
              .compile(PageDocument.of("Page", main(p("Hello"))));
      var page = RenderedPage.of(compiled);

      assertThat(page.elements("head > style")).hasSize(1);
      assertThat(page.element("head > style").data())
          .contains("content: \"<\\/STYLE><script>alert(1)</script>\"");
      assertThat(page.elements("script")).isEmpty();
    }

    @Test
    @DisplayName("external output links one stylesheet asset under the base, without its slash")
    void externalOutputLinksTheStylesheetAsset() {
      var compiled =
          Compiler.forPage()
              .withOutputMode(OutputMode.external("/static/assets/"))
              .compile(PageDocument.of("External", main().p(CssLength.rem(2)).text("Hello")));
      var page = RenderedPage.of(compiled);

      var href = page.element("head > link[rel=stylesheet]").attr("href");
      assertThat(compiled.assets())
          .singleElement()
          .satisfies(asset -> {
            assertThat(asset.path().value()).isEqualTo(href).startsWith("/static/assets/");
            assertThat(asset.contentType()).startsWith("text/css");
            assertThat(asset.textContent()).isEqualTo(compiled.css());
          });
    }

    @Test
    @DisplayName(
        "a page that links its stylesheet declares page transitions itself, before the link")
    void externalOutputDeclaresPageTransitionsInTheHead() {
      var page =
          RenderedPage.of(
              Compiler.forPage()
                  .withOutputMode(OutputMode.external("/assets"))
                  .compile(PageDocument.of("External", main())));

      var style = page.element("style");
      assertThat(page.elements("style")).hasSize(1);
      assertThat(style.data())
          .isEqualTo(
              "@media (prefers-reduced-motion: no-preference){@view-transition{navigation:auto}}");
      assertThat(page.css()).contains(style.data());
      assertThat(page.elements("head > style ~ link[rel=stylesheet]")).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(
        strings = {"assets", "/static/./assets", "/static/../assets", "//assets", "/my assets"})
    @DisplayName("external output rejects a base that is not an exact, URL-safe root-relative path")
    void externalOutputRejectsInexactBase(String base) {
      assertThatIllegalArgumentException().isThrownBy(() -> OutputMode.external(base));
    }
  }

  @Nested
  @DisplayName("Scripts")
  class Scripts {
    private static final String WIDGET =
        "customElements.define('test-widget', class extends HTMLElement {});";

    private static PageDocument withScripts(PageScript... scripts) {
      return PageDocument.of("Scripts", widget(scripts));
    }

    @Test
    @DisplayName("a page script is emitted once per id, inline by default")
    void emitsInlineScriptOncePerId() {
      var page =
          RenderedPage.of(
              withScripts(
                  PageScript.of("test-widget", WIDGET), PageScript.of("test-widget", WIDGET)));

      assertThat(page.elements("script"))
          .singleElement()
          .satisfies(script -> assertThat(script.data().strip()).isEqualTo(WIDGET));
      assertThat(page.compiled().assets()).isEmpty();
    }

    @Test
    @DisplayName("one script id with different sources or imports is reported")
    void rejectsConflictingScriptSourcesAndImports() {
      var script = PageScript.of("chart", WIDGET);
      var imported = script.withImports(ScriptModule.of("dep", "export default 1"));
      for (var other : List.of(imported, PageScript.of("chart", "other()"))) {
        assertThatThrownBy(() -> Compiler.forPage().compile(withScripts(script, other)))
            .isInstanceOf(CompilationException.class)
            .hasMessageContaining("page-script-conflict")
            .hasMessageContaining("chart")
            .hasMessageContaining("first registration");
      }
    }

    @Test
    @DisplayName("repeated portable widgets contribute their bundled behavior once")
    void contributesBundledBehaviorOnce() {
      var page =
          render(
              main()
                  .children(
                      ContentTabs.of("Example").tab("one", "One", p().text("First")),
                      ContentTabs.of("Another").tab("two", "Two", p().text("Second"))));

      assertThat(page.elements("script[type=module]")).hasSize(1);
    }

    @Test
    @DisplayName("an external page script is a module asset the page loads by URL")
    void publishesExternalScriptAsset() {
      var compiled =
          Compiler.forPage()
              .withOutputMode(OutputMode.external("/assets"))
              .compile(withScripts(PageScript.of("test-widget", WIDGET)));
      var script = RenderedPage.of(compiled).element("script[type=module]");

      assertThat(script.data()).isEmpty();
      assertThat(compiled.assets())
          .filteredOn(asset -> asset.path().value().equals(script.attr("src")))
          .singleElement()
          .satisfies(asset -> {
            assertThat(asset.contentType()).startsWith("text/javascript");
            assertThat(asset.textContent()).isEqualTo(WIDGET);
          });
    }

    @Test
    @DisplayName("only a script that blocks rendering holds the first paint, under either output")
    void blocksRenderingOnRequest() {
      var scripts =
          withScripts(
              PageScript.of("late", WIDGET), PageScript.of("early", WIDGET).withBlockingRender());
      for (var mode : List.of(OutputMode.inline(), OutputMode.external("/assets"))) {
        var modules =
            RenderedPage.of(Compiler.forPage().withOutputMode(mode).compile(scripts))
                .elements("script[type=module]");

        assertThat(modules.eachAttr("blocking")).containsExactly("render");
        assertThat(modules)
            .extracting(module -> module.hasAttr("async"))
            .containsExactly(false, true);
      }
    }

    @Test
    @DisplayName("an inline page script cannot close its script element early")
    void inlinePageScriptKeepsItsBodyInsideOneScriptElement() {
      var module = "document.body.innerHTML = '<script></script><b>x</b>';";
      var page = RenderedPage.of(withScripts(PageScript.of("injector", module)));

      assertThat(page.elements("script")).hasSize(1);
      assertThat(page.element("script").data().strip())
          .isEqualTo(module.replace("</script", "<\\/script"));
      assertThat(page.elements("b")).isEmpty();
    }

    @Test
    @DisplayName("escaping an end tag in a script keeps its letter case, so string values survive")
    void scriptEndTagKeepsItsCase() {
      var module = "export const end = '</SCRIPT>';";
      var page = RenderedPage.of(withScripts(PageScript.of("case", module)));

      assertThat(page.element("script").data().strip())
          .isEqualTo("export const end = '<\\/SCRIPT>';");
      assertThat(
              render(
                      DocumentElement.of(main())
                          .child(Documents.script("application/json", "[\"</Script>\"]")))
                  .element("main > script")
                  .data())
          .isEqualTo("[\"<\\/Script>\"]");
    }

    @Test
    @DisplayName("a document script keeps its trusted body inside one script element")
    void documentScriptKeepsItsBodyInsideOneScriptElement() {
      var page =
          render(
              DocumentElement.of(main().child(p().text("Body")))
                  .child(Documents.script("application/json", "{\"end\":\"</script><b>x</b>\"}")));

      assertThat(page.element("main > script[type=application/json]").data())
          .isEqualTo("{\"end\":\"<\\/script><b>x</b>\"}");
      assertThat(page.elements("b")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
          "Put <!-- before <script> in HTML",
          "<!--<SCRIPT src=x></SCRIPT>",
          "<!-- <!-- <script",
          "<!-- note --> <!-- <script",
          "<!--> <!-- <script"
        })
    @DisplayName("script data that quotes HTML keeps its value and the page after it")
    void scriptDataKeepsQuotedMarkup(String text) {
      var page =
          render(
              DocumentElement.of(main())
                  .child(Documents.script("application/json", "[\"" + text + "\"]"))
                  .child(p().text("Body")));

      assertThat(page.element("main > p")).hasText("Body");
      assertThat(Json.parse(page.element("main > script").data()).list())
          .extracting(Json.Node::string)
          .containsExactly(text);
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
          "a <!-- note --> b",
          "<!-- --> <script>",
          "<!--> <script>",
          "<!-- <script> -->",
          "<script> <!-- open"
        })
    @DisplayName("source that leaves its script element intact is published as written")
    void harmlessMarkupIsUnchanged(String text) {
      var source = "show(String.raw`" + text + "`);";
      var page =
          render(
              DocumentElement.of(main())
                  .child(Documents.script("module", source))
                  .child(p().text("Body")));

      assertThat(page.element("main > p")).hasText("Body");
      assertThat(page.element("main > script").data()).isEqualTo(source);
    }
  }

  @Nested
  @DisplayName("Content")
  class Content {
    @ParameterizedTest
    @ValueSource(strings = {"Q&A <draft>", "say \"hi\" & 'bye'", "<script>alert(1)</script>"})
    @DisplayName("untrusted strings round-trip through the title, text and attributes")
    void encodesUntrustedStrings(String value) {
      var page =
          RenderedPage.of(PageDocument.of(value, main(p(value).attr("title", value + "\r\n"))));

      assertThat(page.dom().title()).isEqualTo(value);
      assertThat(page.element("main > p").wholeText()).isEqualTo(value);
      assertThat(page.element("main > p")).hasAttribute("title", value + "\r\n");
      assertThat(page.elements("script")).isEmpty();
      assertThat(page.dom().body().children()).hasSize(1);
    }

    @Test
    @DisplayName("text and attributes are encoded as the OWASP encoder does, whatever they hold")
    void encodesEveryKindOfCharacter() {
      var values =
          IntStream.of(0, 0x80, 0x2000, 0xd7f0, 0xdc00, 0xfdc0, 0xff80)
              .flatMap(start -> IntStream.range(start, start + 0x80))
              .mapToObj(c -> "a<" + (char) c + "&b")
              .toList();
      var html =
          render(
                  main()
                      .children(
                          values.stream().map(value -> p(value).attr("title", value)).toList()))
              .html();

      for (var value : values) {
        assertThat(html)
            .contains(
                "title=\""
                    + Encode.forHtmlAttribute(value).replace("\r", "&#13;")
                    + "\">"
                    + Encode.forHtmlContent(value)
                    + "</p>");
      }
    }

    @Test
    @DisplayName("deferred portals follow priority then sequence")
    void ordersDeferredPortals() {
      var page =
          render(
              DocumentElement.of(div())
                  .children(
                      deferred(
                          DocumentElement.of(
                                  div().id(ElementRef.scoped("toast-high-1")).text("High 1"))
                              .child(
                                  deferred(
                                      div().id(ElementRef.scoped("nested")).text("Nested"), 20)),
                          20),
                      deferred(div().id(ElementRef.scoped("modal-low")).text("Low"), 5),
                      deferred(div().id(ElementRef.scoped("toast-high-2")).text("High 2"), 20)));

      var bodyChildren = page.dom().body().children();

      assertThat(bodyChildren).hasSize(5);
      assertThat(bodyChildren.subList(1, 5))
          .extracting(e -> e.id())
          .containsExactly("modal-low", "nested", "toast-high-1", "toast-high-2");
    }

    @Test
    @DisplayName("an invoker carries its custom command and payload, followed by its tooltip")
    void emitsCustomCommands() {
      var panel = div().id(ElementRef.scoped("panel")).popover(PopoverMode.AUTO).text("Ready");
      var archive = Command.custom("workspace", "archive", Map.of("data-project-id", "core"));
      var page =
          renderMain(
              button()
                  .command(panel.ref(), archive)
                  .tooltip(tip -> tip.text("Archive now"))
                  .text("Archive"),
              panel);
      var invoker = page.element("button[command^=--]");

      assertThat(page.target(invoker, "commandfor")).hasAttribute("popover", "auto");
      assertThat(invoker).hasAttribute("data-project-id", "core");
      assertThat(page.target(invoker, "aria-describedby"))
          .isEqualTo(invoker.nextElementSibling())
          .hasText("Archive now");
    }

    @Test
    @DisplayName("style text is raw CSS, not HTML-encoded text")
    void styleTextIsRawCss() {
      var css = "main > p::after{content:\"&\"}";
      DocumentComponent styled =
          context -> {
            context.contributeHead(el(HtmlTag.STYLE).attr("data-own", "").text(css));
            return main().child(p().text("Body"));
          };

      var page = RenderedPage.of(PageDocument.of("Styled", styled));

      assertThat(page.element("style[data-own]").data()).isEqualTo(css);
    }

    @Test
    @DisplayName("style text stays intact when a closing sequence spans a fragment")
    void styleTextAcrossFragments() {
      DocumentComponent styled =
          context -> {
            context.contributeHead(
                el(HtmlTag.STYLE)
                    .attr("data-own", "")
                    .text("p::after{content:\"</St")
                    .child(Elements.fragment(Elements.text("Yl")))
                    .text("e>\"}"));
            return main().child(p().text("Body"));
          };

      var page = RenderedPage.of(PageDocument.of("Styled", styled));

      assertThat(page.element("style[data-own]").data())
          .isEqualTo("p::after{content:\"<\\/StYle>\"}");
    }

    @ParameterizedTest
    @ValueSource(strings = {"\nindented", "\n\nblank first line"})
    @DisplayName("preformatted text keeps a leading line feed")
    void preKeepsLeadingLineFeed(String text) {
      assertThat(render(main().child(pre().text(text))).element("pre").wholeText()).isEqualTo(text);
      assertThat(render(main().child(pre().text("").text(text))).element("pre").wholeText())
          .isEqualTo(text);
    }
  }
}
