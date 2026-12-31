package dev.nthings.tessera.cli.browser;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;
import static dev.nthings.tessera.document.Documents.rawHtml;
import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.cli.protocol.Project;
import dev.nthings.tessera.cli.protocol.Reply;
import dev.nthings.tessera.cli.protocol.Request.Inspection;
import dev.nthings.tessera.cli.protocol.Request.Measure;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.Inspector;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SourceInspectionIT {
  private static JsonObject report(Reply reply) {
    assertThat(reply.exit()).as(reply.text()).isZero();
    return JsonParser.parseString(reply.json())
        .getAsJsonObject()
        .getAsJsonObject("data")
        .getAsJsonArray("viewports")
        .get(0)
        .getAsJsonObject()
        .getAsJsonObject("report");
  }

  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void sharedCssResolvesToTheWriteOnTheSelectedCard(String engine) {
    var snapshot =
        Inspector.of(
                Compiler.forSite()
                    .withOutputMode(OutputMode.external("/assets", OutputMode.Stylesheets.ROUTE)))
            .route(
                () -> {
                  var latency = section().text("Response time").inlineSize(pct(100));
                  var traffic = section().attr("data-src", "traffic.webp").text("Traffic");
                  traffic.inlineSize(pct(100));
                  var cards = main(latency, traffic).grid().inlineSize(px(300));
                  return SiteDefinition.of(
                      SiteRoute.of("/", PageDocument.of("Monitor", cards)),
                      SiteRoute.of("/help", PageDocument.of("Help", main(h1("Help")))));
                },
                "/")
            .orElseThrow();
    var measure =
        new Measure(
            "/",
            "section[data-src=\"traffic.webp\"]",
            Inspection.PROPERTY,
            "inline-size",
            List.of(390),
            engine,
            "rest",
            "",
            "",
            List.of());
    var reply =
        BrowserInspection.inspect(
            measure,
            "/",
            snapshot.site(),
            snapshot.styles(),
            BrowserInspection.Input.project(new Project(Path.of("").toAbsolutePath(), "", true)));
    var result = report(reply);
    var urls =
        JsonParser.parseString(reply.json())
            .getAsJsonObject()
            .getAsJsonObject("data")
            .getAsJsonArray("stylesheets");
    assertThat(urls.asList().stream().map(url -> url.getAsString()).toList())
        .hasSize(2)
        .containsExactlyElementsOf(snapshot.site().stylesheets("/"));
    assertThat(result.get("computed").getAsString()).isEqualTo("300px");
    var nodes = result.getAsJsonArray("nodes");
    var target = nodes.get(0).getAsJsonObject();
    var writer =
        target.getAsJsonArray("matches").get(0).getAsJsonObject().getAsJsonObject("writer");
    var card = target.getAsJsonObject("origin").getAsJsonObject("application");
    assertThat(writer.get("file").getAsString()).isEqualTo("SourceInspectionIT.java");
    assertThat(writer.get("line").getAsInt()).isGreaterThan(card.get("line").getAsInt());
    assertThat(
            nodes
                .get(1)
                .getAsJsonObject()
                .getAsJsonObject("sizeContext")
                .get("display")
                .getAsString())
        .isEqualTo("grid");
  }

  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void anEmbeddedWidgetCanOnlyUseItsHostAsContext(String engine) {
    var snapshot =
        Inspector.of(Compiler.forSite())
            .route(
                () -> {
                  var view =
                      DocumentElement.of(main())
                          .child(
                              rawHtml(
                                  "<article data-src=\"thumbnail.png\"><button>Expand photo</button></article>"));
                  return SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Gallery", view)));
                },
                "/")
            .orElseThrow();
    var measure =
        new Measure(
            "/",
            "article, button",
            Inspection.LAYOUT,
            "",
            List.of(390),
            engine,
            "rest",
            "",
            "",
            List.of());
    var boxes =
        report(
                BrowserInspection.inspect(
                    measure,
                    "/",
                    snapshot.site(),
                    snapshot.styles(),
                    BrowserInspection.Input.project(
                        new Project(Path.of("").toAbsolutePath(), "", true))))
            .getAsJsonArray("boxes");
    assertThat(boxes.asList())
        .hasSize(2)
        .allSatisfy(item -> {
          var box = item.getAsJsonObject();
          var origin = box.getAsJsonObject("origin");
          assertThat(origin.get("status").getAsString()).isEqualTo("unknown");
          var context = origin.getAsJsonObject("context");
          assertThat(context.get("element").getAsString()).isEqualTo("main");
          assertThat(context.getAsJsonObject("site").get("file").getAsString())
              .isEqualTo("SourceInspectionIT.java");
        });
  }
}
