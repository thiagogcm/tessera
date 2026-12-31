package dev.nthings.tessera.cli.browser;

import static dev.nthings.tessera.cli.browser.Inspections.*;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.pct;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.document.Documents.rawHtml;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.cli.protocol.Request.Inspection;
import dev.nthings.tessera.cli.protocol.Request.Measure;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SourceInspectionIT {
  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void sharedCssResolvesToTheWriteOnTheSelectedCard(String engine) {
    var monitor =
        build(
            Compiler.forSite()
                .withOutputMode(OutputMode.external("/assets", OutputMode.Stylesheets.ROUTE)),
            "/",
            () -> {
              var latency = section().text("Response time").inlineSize(pct(100));
              var traffic = section().attr("data-src", "traffic.webp").text("Traffic");
              traffic.inlineSize(pct(100));
              var cards = main(latency, traffic).grid().inlineSize(px(300));
              return SiteDefinition.of(
                  SiteRoute.of("/", PageDocument.of("Monitor", cards)),
                  SiteRoute.of("/help", PageDocument.of("Help", main(h1("Help")))));
            });
    var reply =
        inspect(property(engine, "section[data-src=\"traffic.webp\"]", "inline-size"), monitor);
    assertThat(data(reply).getAsJsonArray("stylesheets").asList())
        .hasSize(2)
        .extracting(url -> url.getAsString())
        .containsExactlyElementsOf(monitor.site().stylesheets("/"));
    var result = report(reply);
    assertThat(result.get("computed").getAsString()).isEqualTo("300px");
    var nodes = objects(result, "nodes");
    var writer = objects(nodes.getFirst(), "matches").getFirst().getAsJsonObject("writer");
    var card = nodes.getFirst().getAsJsonObject("origin").getAsJsonObject("application");
    assertThat(writer.get("file").getAsString()).isEqualTo("SourceInspectionIT.java");
    assertThat(writer.get("line").getAsInt()).isGreaterThan(card.get("line").getAsInt());
    assertThat(nodes.get(1).getAsJsonObject("sizeContext").get("display").getAsString())
        .isEqualTo("grid");
  }

  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void tokenSpacingResolvesToTheShorthandThatSetIt(String engine) {
    var reply =
        inspect(
            property(engine, "section", "padding-block-start"),
            () -> {
              var card = section().text("Traffic");
              card.py(Tokens.CONTROL_FONT_SIZE);
              return PageDocument.of("Monitor", main(card));
            });
    var target = objects(report(reply), "nodes").getFirst();
    var match = objects(target, "matches").getFirst();
    assertThat(match.get("property").getAsString()).isEqualTo("padding-block");
    assertThat(match.get("value").getAsString()).isEqualTo("var(--control-font-size)");
    assertThat(match.getAsJsonObject("writer").get("line").getAsInt())
        .isGreaterThan(
            target.getAsJsonObject("origin").getAsJsonObject("application").get("line").getAsInt());
    assertThat(reply.text()).contains("Strongest  padding-block: var(--control-font-size)");
  }

  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void aMisspelledPropertyIsAUsageError(String engine) {
    var reply =
        inspect(
            property(engine, "main", "inline-sise"),
            () -> PageDocument.of("Monitor", main(h1("Monitor"))));
    assertThat(reply.exit()).isEqualTo(2);
    assertThat(reply.error().message()).contains("inline-sise");
  }

  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void anEmbeddedWidgetCanOnlyUseItsHostAsContext(String engine) {
    var reply =
        inspect(
            measure(engine, Inspection.LAYOUT, "article, button", 390),
            () -> {
              var view =
                  DocumentElement.of(main())
                      .child(
                          rawHtml(
                              "<article data-src=\"thumbnail.png\"><button>Expand photo</button></article>"));
              return PageDocument.of("Gallery", view);
            });
    assertThat(objects(report(reply), "boxes"))
        .hasSize(2)
        .allSatisfy(box -> {
          var origin = box.getAsJsonObject("origin");
          assertThat(origin.get("status").getAsString()).isEqualTo("unknown");
          var context = origin.getAsJsonObject("context");
          assertThat(context.get("element").getAsString()).isEqualTo("main");
          assertThat(context.getAsJsonObject("site").get("file").getAsString())
              .isEqualTo("SourceInspectionIT.java");
        });
  }

  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void readsARouteWhoseUrlTheBrowserEncodes(String engine) {
    var menu =
        build(
            Compiler.forSite(),
            "/thé",
            () -> SiteDefinition.of(SiteRoute.of("/thé", PageDocument.of("Tea", main(h1("Tea"))))));
    var request =
        new Measure(
            "/thé", "h1", Inspection.LAYOUT, "", List.of(390), engine, "rest", "", "", List.of());
    var reply = inspect(request, menu);
    assertThat(data(reply).get("route").getAsString()).isEqualTo("/thé/");
  }
}
