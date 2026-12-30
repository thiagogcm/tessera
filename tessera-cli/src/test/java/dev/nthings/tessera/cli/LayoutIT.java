package dev.nthings.tessera.cli;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.px;
import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonParser;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LayoutIT {
  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void wideTimelineScrollsInsideItsPanelOnPhones(String engine) {
    var snapshot =
        Compiler.forSite()
            .inspectSite(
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
        new ProjectCommands.Measure(
            "/",
            "section",
            ProjectCommands.Inspection.LAYOUT,
            "",
            List.of(390, 1024),
            engine,
            "rest",
            "",
            "",
            List.of());
    var reply = BrowserInspection.inspect(measure, "/", snapshot.site(), snapshot.styles(), "");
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
        Compiler.forSite()
            .inspectSite(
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
        new ProjectCommands.Measure(
            "/",
            "section",
            ProjectCommands.Inspection.LAYOUT,
            "",
            List.of(390),
            engine,
            "rest",
            "",
            "",
            List.of());
    var reply = BrowserInspection.inspect(measure, "/", snapshot.site(), snapshot.styles(), "");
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
