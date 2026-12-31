package dev.nthings.tessera.cli.browser;

import static dev.nthings.tessera.cli.browser.Inspections.*;
import static dev.nthings.tessera.core.Elements.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonObject;
import dev.nthings.tessera.cli.protocol.Request.Inspection;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.Modal;
import dev.nthings.tessera.core.BuiltinCommand;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class KeyboardIT {
  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void enteringALinkNeverCombinesTheDestinationWithTheInitialDeclaration(String engine) {
    var orders =
        build(
            Compiler.forSite(),
            "/",
            () ->
                SiteDefinition.of(
                    SiteRoute.of(
                        "/",
                        PageDocument.of(
                            "Orders", main(a("/thé/", "Tea"), section().text("Orders")))),
                    SiteRoute.of("/thé/", PageDocument.of("Tea", main(section().text("Tea"))))));
    var reply = inspect(press(property(engine, "section", "inline-size"), "a", "Enter"), orders);
    assertThat(reply.error().code()).isEqualTo("keyboard.navigation");
    assertThat(reply.error().next())
        .singleElement()
        .satisfies(command -> {
          assertThat(command)
              .containsSequence("inspect", "/thé/")
              .containsSequence("--target", "web")
              .doesNotContain("--press", "--from");
        });
  }

  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void aFragmentLinkKeepsTheSameDocumentAndRecordsTheDestination(String engine) {
    var reply =
        inspect(
            press(measure(engine, Inspection.ACCESSIBILITY, "button", 390), "a", "Enter"),
            () ->
                PageDocument.of(
                    "Orders",
                    main(
                        a("#details", "Details"),
                        button("Order details").id(ElementRef.page("details")))));
    var step = objects(viewports(reply).getFirst(), "steps").get(1);
    assertThat(step.get("url").getAsString()).isEqualTo("/#details");
    assertThat(name(step)).isEqualTo("Order details");
  }

  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void followsNativeTabOrderIntoADialogAndBackToTheOpener(String engine) {
    var reply =
        inspect(
            press(
                measure(engine, Inspection.KEYBOARD, "", 390),
                "",
                "Tab",
                "Enter",
                "Escape",
                "Tab",
                "Shift+Tab"),
            () -> {
              var details = Modal.of("Checkout details").scopeId("order").closeLabel("Done");
              var view =
                  main(
                      Button.of("View checkout")
                          .command(details.dialogRef(), BuiltinCommand.SHOW_MODAL),
                      button("Refund").boolAttr("disabled"),
                      button("Print receipt"),
                      details);
              return PageDocument.of("Order history", view);
            });
    var steps = objects(viewports(reply).getFirst(), "steps");
    assertThat(steps.getFirst().get("focus").isJsonNull()).isTrue();
    assertThat(steps.stream().skip(1).map(KeyboardIT::name))
        .containsExactly(
            "View checkout", "Done", "View checkout", "Print receipt", "View checkout");
    assertThat(steps.get(2).getAsJsonObject("focus").get("inModal").getAsBoolean()).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void readsTheRevealedReportAfterTheDisclosureOpens(String engine) {
    var reply =
        inspect(
            press(
                measure(engine, Inspection.ACCESSIBILITY, "details button", 390, 1024),
                "summary",
                "Enter",
                "Tab"),
            () -> {
              var open = summary("View samples");
              var sample = button("Inspect 00:37");
              return PageDocument.of("Latency", main(details(open, sample)));
            });
    assertThat(viewports(reply))
        .hasSize(2)
        .allSatisfy(view -> {
          var steps = objects(view, "steps");
          assertThat(expanded(steps.get(0))).isFalse();
          assertThat(expanded(steps.get(1))).isTrue();
          assertThat(name(steps.get(2))).isEqualTo("Inspect 00:37");
          var report = view.getAsJsonObject("report");
          var buttonOrigin = report.getAsJsonObject("origin");
          assertThat(buttonOrigin.getAsJsonObject("application").get("file").getAsString())
              .isEqualTo("KeyboardIT.java");
          assertThat(steps.get(2).getAsJsonObject("accessibility").get("origin"))
              .isEqualTo(buttonOrigin);
          assertThat(steps.get(0).getAsJsonObject("accessibility").get("origin"))
              .isNotEqualTo(buttonOrigin);
          assertThat(objects(report, "tree").getFirst().get("name").getAsString())
              .isEqualTo("Inspect 00:37");
        });
  }

  private static boolean expanded(JsonObject step) {
    return step.getAsJsonObject("focus").get("expanded").getAsBoolean();
  }

  private static String name(JsonObject step) {
    return objects(step.getAsJsonObject("accessibility"), "tree")
        .getFirst()
        .get("name")
        .getAsString();
  }
}
