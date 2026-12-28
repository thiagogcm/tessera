package example;

import static dev.nthings.tessera.core.Elements.form;
import static dev.nthings.tessera.core.Elements.h1;

import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.Field;
import dev.nthings.tessera.components.Select;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.page.PageDocument;

public class Form {
  public static void main(String[] args) {
    var delivery =
        Select.of("delivery")
            .option("standard", "Standard")
            .option("express", "Express")
            .initialValue("express");
    var field =
        Field.of("Delivery", delivery)
            .hint("Choose a shipping speed.")
            .validation(true, "Express is unavailable for this address.")
            .scopeStyles(s -> s.part(Field.LABEL, label -> label.fontWeight(600)));
    var page = PageDocument.of("Shipping", Elements.main(h1("Shipping"), form(field)));

    var html = Compiler.forPage().compile(page).html();
    assert html.contains("for=\"");
    assert html.contains("aria-describedby=\"");
    assert html.contains("aria-invalid=\"true\"");
    assert html.contains("aria-errormessage=\"");
    assert html.contains("value=\"express\" selected");
  }
}
