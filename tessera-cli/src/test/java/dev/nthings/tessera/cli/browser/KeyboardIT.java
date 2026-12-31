package dev.nthings.tessera.cli.browser;

import static dev.nthings.tessera.core.Elements.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.nthings.tessera.cli.protocol.Project;
import dev.nthings.tessera.cli.protocol.Reply;
import dev.nthings.tessera.cli.protocol.Request.Inspection;
import dev.nthings.tessera.cli.protocol.Request.Measure;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.Inspector;
import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.Modal;
import dev.nthings.tessera.core.BuiltinCommand;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class KeyboardIT {
  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void enteringALinkNeverCombinesTheDestinationWithTheInitialDeclaration(String engine) {
    var snapshot =
        Inspector.of(Compiler.forSite())
            .route(
                () ->
                    SiteDefinition.of(
                        SiteRoute.of(
                            "/",
                            PageDocument.of(
                                "Orders", main(a("/sales/", "Sales"), section().text("Orders")))),
                        SiteRoute.of(
                            "/sales/", PageDocument.of("Sales", main(section().text("Sales"))))),
                "/")
            .orElseThrow();
    var request =
        new Measure(
            "/",
            "section",
            Inspection.PROPERTY,
            "inline-size",
            List.of(390),
            engine,
            "rest",
            "",
            "a",
            List.of("Enter"));
    var reply =
        BrowserInspection.inspect(
            request,
            "/",
            snapshot.site(),
            snapshot.styles(),
            BrowserInspection.Input.project(
                new Project(Path.of("").toAbsolutePath(), "web", true)));
    assertThat(reply.error().code()).isEqualTo("keyboard.navigation");
    assertThat(reply.error().next())
        .singleElement()
        .satisfies(command -> {
          assertThat(command)
              .containsSequence("inspect", "/sales/")
              .containsSequence("--target", "web")
              .doesNotContain("--press", "--from");
        });
  }

  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void aFragmentLinkKeepsTheSameDocumentAndRecordsTheDestination(String engine) {
    var snapshot =
        Inspector.of(Compiler.forSite())
            .route(
                () ->
                    SiteDefinition.of(
                        SiteRoute.of(
                            "/",
                            PageDocument.of(
                                "Orders",
                                main(
                                    a("#details", "Details"),
                                    button("Order details")
                                        .id(
                                            dev.nthings.tessera.core.ElementRef.page(
                                                "details")))))),
                "/")
            .orElseThrow();
    var request =
        new Measure(
            "/",
            "button",
            Inspection.ACCESSIBILITY,
            "",
            List.of(390),
            engine,
            "rest",
            "",
            "a",
            List.of("Enter"));
    var reply =
        BrowserInspection.inspect(
            request,
            "/",
            snapshot.site(),
            snapshot.styles(),
            BrowserInspection.Input.project(new Project(Path.of("").toAbsolutePath(), "", true)));
    var step = viewport(reply).getAsJsonArray("steps").get(1).getAsJsonObject();
    assertThat(step.get("url").getAsString()).isEqualTo("/#details");
    assertThat(name(step)).isEqualTo("Order details");
  }

  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void followsNativeTabOrderIntoADialogAndBackToTheOpener(String engine) {
    var snapshot =
        Inspector.of(Compiler.forSite())
            .route(
                () -> {
                  var details = Modal.of("Checkout details").scopeId("order").closeLabel("Done");
                  var view =
                      main(
                          Button.of("View checkout")
                              .command(details.dialogRef(), BuiltinCommand.SHOW_MODAL),
                          button("Refund").boolAttr("disabled"),
                          button("Print receipt"),
                          details);
                  return SiteDefinition.of(
                      SiteRoute.of("/", PageDocument.of("Order history", view)));
                },
                "/")
            .orElseThrow();
    var measure =
        new Measure(
            "/",
            "",
            Inspection.KEYBOARD,
            "",
            List.of(390),
            engine,
            "rest",
            "",
            "",
            List.of("Tab", "Enter", "Escape", "Tab", "Shift+Tab"));
    var reply =
        BrowserInspection.inspect(
            measure,
            "/",
            snapshot.site(),
            snapshot.styles(),
            BrowserInspection.Input.project(new Project(Path.of("").toAbsolutePath(), "", true)));
    var steps = viewport(reply).getAsJsonArray("steps");
    assertThat(steps.get(0).getAsJsonObject().get("focus").isJsonNull()).isTrue();
    assertThat(name(steps.get(1).getAsJsonObject())).isEqualTo("View checkout");
    var close = steps.get(2).getAsJsonObject();
    assertThat(close.getAsJsonObject("focus").get("inModal").getAsBoolean()).isTrue();
    assertThat(name(close)).isEqualTo("Done");
    assertThat(name(steps.get(3).getAsJsonObject())).isEqualTo("View checkout");
    assertThat(name(steps.get(4).getAsJsonObject())).isEqualTo("Print receipt");
    assertThat(name(steps.get(5).getAsJsonObject())).isEqualTo("View checkout");
  }

  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void readsTheRevealedReportAfterTheDisclosureOpens(String engine) {
    var snapshot =
        Inspector.of(Compiler.forSite())
            .route(
                () -> {
                  var open = summary("View samples");
                  var sample = button("Inspect 00:37");
                  var page = PageDocument.of("Latency", main(details(open, sample)));
                  return SiteDefinition.of(SiteRoute.of("/", page));
                },
                "/")
            .orElseThrow();
    var measure =
        new Measure(
            "/",
            "details button",
            Inspection.ACCESSIBILITY,
            "",
            List.of(390, 1024),
            engine,
            "rest",
            "",
            "summary",
            List.of("Enter", "Tab"));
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
    for (var item : views) {
      var result = item.getAsJsonObject();
      var steps = result.getAsJsonArray("steps");
      assertThat(
              steps
                  .get(0)
                  .getAsJsonObject()
                  .getAsJsonObject("focus")
                  .get("expanded")
                  .getAsBoolean())
          .isFalse();
      assertThat(
              steps
                  .get(1)
                  .getAsJsonObject()
                  .getAsJsonObject("focus")
                  .get("expanded")
                  .getAsBoolean())
          .isTrue();
      assertThat(name(steps.get(2).getAsJsonObject())).isEqualTo("Inspect 00:37");
      var buttonOrigin = result.getAsJsonObject("report").getAsJsonObject("origin");
      assertThat(buttonOrigin.getAsJsonObject("application").get("file").getAsString())
          .isEqualTo("KeyboardIT.java");
      assertThat(steps.get(2).getAsJsonObject().getAsJsonObject("accessibility").get("origin"))
          .isEqualTo(buttonOrigin);
      assertThat(steps.get(0).getAsJsonObject().getAsJsonObject("accessibility").get("origin"))
          .isNotEqualTo(buttonOrigin);
      assertThat(
              result
                  .getAsJsonObject("report")
                  .getAsJsonArray("tree")
                  .get(0)
                  .getAsJsonObject()
                  .get("name")
                  .getAsString())
          .isEqualTo("Inspect 00:37");
    }
  }

  private static String name(JsonObject step) {
    return step.getAsJsonObject("accessibility")
        .getAsJsonArray("tree")
        .get(0)
        .getAsJsonObject()
        .get("name")
        .getAsString();
  }

  private static JsonObject viewport(Reply reply) {
    assertThat(reply.exit()).as(reply.text()).isZero();
    return JsonParser.parseString(reply.json())
        .getAsJsonObject()
        .getAsJsonObject("data")
        .getAsJsonArray("viewports")
        .get(0)
        .getAsJsonObject();
  }
}
