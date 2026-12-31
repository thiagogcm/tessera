package dev.nthings.tessera.cli.browser;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.px;
import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonParser;
import dev.nthings.tessera.cli.protocol.Project;
import dev.nthings.tessera.cli.protocol.Request;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.Inspector;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LayoutIT {
  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void positionalProbesStayAtTheirOwnWidthWhenCardsReorder(String engine) {
    var snapshot =
        Inspector.of(Compiler.forSite())
            .route(
                () -> {
                  DocumentComponent report =
                      context -> {
                        context.contributeScript(
                            PageScript.of(
                                "cards",
                                """
                                const row = document.querySelector("main");
                                if (matchMedia("(min-width: 900px)").matches) row.append(row.firstElementChild);
                                row.dataset.ready = "true";
                                """));
                        return main(
                            section().text("Orders").inlineSize(px(210)),
                            section().text("Revenue").inlineSize(px(280)),
                            section().text("Forecast").ariaLabel("Forecast"));
                      };
                  return SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Dashboard", report)));
                },
                "/")
            .orElseThrow();
    var request =
        new Request.Measure(
            "/",
            "section",
            Request.Inspection.LAYOUT,
            "",
            List.of(390, 1440),
            engine,
            "rest",
            "main[data-ready]",
            "",
            List.of());
    var reply =
        BrowserInspection.inspect(
            request,
            "/",
            snapshot.site(),
            snapshot.styles(),
            BrowserInspection.Input.project(new Project(Path.of("").toAbsolutePath(), "", true)));
    assertThat(reply.exit()).as(reply.text()).isZero();
    assertThat(reply.next())
        .anySatisfy(command ->
            assertThat(command)
                .containsSequence("--width", "390", "--width", "1440")
                .anyMatch(arg -> arg.contains("Forecast")));
    var byPosition =
        reply.next().stream()
            .filter(command -> command.stream().noneMatch(arg -> arg.contains("Forecast")))
            .toList();
    assertThat(byPosition)
        .isNotEmpty()
        .allSatisfy(command -> {
          assertThat(command).containsSequence("--ready", "main[data-ready]");
          assertThat(command).containsOnlyOnce("--width");
        });
    assertThat(byPosition)
        .anyMatch(command -> command.contains("390"))
        .anyMatch(command -> command.contains("1440"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void wideTimelineScrollsInsideItsPanelOnPhones(String engine) {
    var snapshot =
        Inspector.of(Compiler.forSite())
            .route(
                () -> {
                  var timeline =
                      section(div("Recorded minute").inlineSize(px(720)))
                          .ariaLabel("Timeline")
                          .overflowX(Overflow.AUTO);
                  return SiteDefinition.of(
                      SiteRoute.of("/", PageDocument.of("Traffic", main(timeline))));
                },
                "/")
            .orElseThrow();
    var measure =
        new Request.Measure(
            "/",
            "section",
            Request.Inspection.LAYOUT,
            "",
            List.of(390, 1024),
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
    assertThat(reply.exit()).as(reply.text()).isZero();
    var views =
        JsonParser.parseString(reply.json())
            .getAsJsonObject()
            .getAsJsonObject("data")
            .getAsJsonArray("viewports");
    var phone = views.get(0).getAsJsonObject().getAsJsonObject("report");
    var panel = phone.getAsJsonArray("boxes").get(0).getAsJsonObject();
    assertThat(phone.get("pageOverflowX").getAsInt()).isZero();
    assertThat(panel.get("overflowX").getAsInt()).isPositive();
    assertThat(panel.get("width").getAsDouble()).isBetween(300d, 390d);
    assertThat(
            panel
                .getAsJsonObject("origin")
                .getAsJsonObject("application")
                .get("file")
                .getAsString())
        .isEqualTo("LayoutIT.java");
    var desktop = views.get(1).getAsJsonObject().getAsJsonObject("report");
    assertThat(desktop.getAsJsonArray("boxes").get(0).getAsJsonObject().get("overflowX").getAsInt())
        .isZero();
  }

  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void detectsAMisalignedLeftEdgeWithoutTreatingCollapsedContentAsABlockAtZero(String engine) {
    var snapshot =
        Inspector.of(Compiler.forSite())
            .route(
                () -> {
                  var panels =
                      main(
                          section().text("Latency"),
                          section().text("Traffic").ms(px(12.5)),
                          section().text("Legend").hidden());
                  return SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Service", panels)));
                },
                "/")
            .orElseThrow();
    var measure =
        new Request.Measure(
            "/",
            "section",
            Request.Inspection.LAYOUT,
            "",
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
    assertThat(reply.exit()).as(reply.text()).isZero();
    var report =
        JsonParser.parseString(reply.json())
            .getAsJsonObject()
            .getAsJsonObject("data")
            .getAsJsonArray("viewports")
            .get(0)
            .getAsJsonObject()
            .getAsJsonObject("report");
    var edges = report.getAsJsonObject("edgeSpread");
    assertThat(edges.get("left").getAsDouble()).isEqualTo(12.5);
    assertThat(edges.get("right").getAsDouble()).isZero();
    assertThat(report.getAsJsonArray("boxes").get(2).getAsJsonObject().get("hasBox").getAsBoolean())
        .isFalse();
  }
}
