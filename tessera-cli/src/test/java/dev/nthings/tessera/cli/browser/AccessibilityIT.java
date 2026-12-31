package dev.nthings.tessera.cli.browser;

import static dev.nthings.tessera.cli.browser.Inspections.*;
import static dev.nthings.tessera.core.Elements.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonElement;
import dev.nthings.tessera.cli.protocol.Request.Inspection;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.page.PageDocument;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AccessibilityIT {
  @ParameterizedTest
  @ValueSource(strings = {"chromium", "firefox"})
  void describesTheShippingGroupUsingItsLegendAndWrappedLabel(String engine) {
    var reply =
        inspect(
            measure(engine, Inspection.ACCESSIBILITY, "fieldset", 390),
            () ->
                PageDocument.of(
                    "Checkout",
                    main(
                        h1("Review cart"),
                        fieldset(
                            legend("Shipping"),
                            label("Address").child(input(InputType.TEXT)),
                            button("Use previous address").hidden(),
                            button("Continue").boolAttr("disabled")))));
    var group = objects(report(reply), "tree").getFirst();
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
