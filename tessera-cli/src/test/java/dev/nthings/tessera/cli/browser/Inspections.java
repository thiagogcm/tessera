package dev.nthings.tessera.cli.browser;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.nthings.tessera.cli.protocol.Project;
import dev.nthings.tessera.cli.protocol.Reply;
import dev.nthings.tessera.cli.protocol.Request.Inspection;
import dev.nthings.tessera.cli.protocol.Request.Measure;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.Inspector;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.IntStream;

/// Inspects one route of a site with the evidence of the build that published it.
final class Inspections {
  private Inspections() {}

  static Measure measure(String engine, Inspection mode, String selector, int... widths) {
    var list = IntStream.of(widths).boxed().toList();
    return new Measure("/", selector, mode, "", list, engine, "rest", "", "", List.of());
  }

  static Measure property(String engine, String selector, String property) {
    return new Measure(
        "/",
        selector,
        Inspection.PROPERTY,
        property,
        List.of(390),
        engine,
        "rest",
        "",
        "",
        List.of());
  }

  /// Focuses `from`, unless it is empty, and sends `keys` before the measurement.
  static Measure press(Measure last, String from, String... keys) {
    return new Measure(
        last.route(),
        last.selector(),
        last.mode(),
        last.property(),
        last.widths(),
        last.engine(),
        last.state(),
        last.ready(),
        from,
        List.of(keys));
  }

  static Inspector.RouteInspection build(
      Compiler compiler, String route, Supplier<SiteDefinition> site) {
    return Inspector.of(compiler).route(site, route).orElseThrow();
  }

  static Reply inspect(Measure measure, Inspector.RouteInspection build) {
    return BrowserInspection.inspect(
        measure,
        build.site(),
        build.styles(),
        BrowserInspection.Input.project(new Project(Path.of("").toAbsolutePath(), "web", true)));
  }

  static Reply inspect(Measure measure, Supplier<PageDocument> page) {
    return inspect(
        measure,
        build(Compiler.forSite(), "/", () -> SiteDefinition.of(SiteRoute.of("/", page.get()))));
  }

  static JsonObject data(Reply reply) {
    assertThat(reply.exit()).as(reply.text()).isZero();
    return JsonParser.parseString(reply.json()).getAsJsonObject().getAsJsonObject("data");
  }

  static List<JsonObject> viewports(Reply reply) {
    return objects(data(reply), "viewports");
  }

  /// The report of the first viewport.
  static JsonObject report(Reply reply) {
    return viewports(reply).getFirst().getAsJsonObject("report");
  }

  static List<JsonObject> objects(JsonObject owner, String list) {
    return owner.getAsJsonArray(list).asList().stream()
        .map(item -> item.getAsJsonObject())
        .toList();
  }
}
