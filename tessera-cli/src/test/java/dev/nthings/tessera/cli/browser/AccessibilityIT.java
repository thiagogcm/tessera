package dev.nthings.tessera.cli.browser;

import static dev.nthings.tessera.core.Elements.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.nthings.tessera.cli.protocol.Project;
import dev.nthings.tessera.cli.protocol.Request.Inspection;
import dev.nthings.tessera.cli.protocol.Request.Measure;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.Inspector;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AccessibilityIT {
  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void describesTheShippingGroupUsingItsLegendAndWrappedLabel(String engine) {
    var snapshot =
        Inspector.of(Compiler.forSite())
            .route(
                () ->
                    SiteDefinition.of(
                        SiteRoute.of(
                            "/",
                            PageDocument.of(
                                "Checkout",
                                main(
                                    h1("Review cart"),
                                    fieldset(
                                        legend("Shipping"),
                                        label("Address").child(input(InputType.TEXT)),
                                        button("Use previous address").hidden(),
                                        button("Continue").boolAttr("disabled")))))),
                "/")
            .orElseThrow();
    var measure =
        new Measure(
            "/",
            "fieldset",
            Inspection.ACCESSIBILITY,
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
    var group = report.getAsJsonArray("tree").get(0).getAsJsonObject();
    assertThat(group.get("name").getAsString()).isEqualTo("Shipping");
    var controls =
        group.getAsJsonArray("children").asList().stream()
            .filter(JsonElement::isJsonObject)
            .map(JsonElement::getAsJsonObject)
            .toList();
    assertThat(controls)
        .anyMatch(node ->
            node.get("role").getAsString().equals("textbox")
                && node.get("name").getAsString().equals("Address"));
    assertThat(controls)
        .filteredOn(node -> node.get("role").getAsString().equals("button"))
        .singleElement()
        .satisfies(button -> {
          assertThat(button.get("name").getAsString()).isEqualTo("Continue");
          assertThat(button.get("disabled").getAsBoolean()).isTrue();
        });
    assertThat(reply.text())
        .contains("Shipping", "Address", "Continue")
        .doesNotContain("Review cart", "Use previous address");
  }
}
