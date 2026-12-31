package dev.nthings.tessera.showcase;

import static dev.nthings.tessera.core.Elements.span;

import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.Field;
import dev.nthings.tessera.components.Forms;
import dev.nthings.tessera.components.Grid;
import dev.nthings.tessera.components.Select;
import dev.nthings.tessera.components.Size;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Tone;

/// Text fields with validation, auto-growing textareas, switches, and customizable selects.
final class FormsPage {

  private FormsPage() {}

  static Page page() {
    return Page.ofDemos(
        "/forms/",
        "Forms",
        "Forms",
        "Accessible fields that validate only after interaction, controls that size to their "
            + "content, and fully styleable selects — all native form elements.",
        fields(),
        textarea(),
        switches(),
        select(),
        actions());
  }

  private static Demo fields() {
    return Demo.of("fields", "Fields & validation")
        .summary(
            "Fields wire label, hint and error through compiler-resolved ids (for, "
                + "aria-describedby, aria-errormessage). Errors appear only after the user edits "
                + "the field, and a tooltip anchors to the input.")
        .features(":user-invalid", ":user-valid", "aria-errormessage", "popover=\"hint\"")
        .example(
            Grid.autoFit(
                    CssLength.rem(16),
                    Field.of(
                            "Full name",
                            Forms.input("fullName", InputType.TEXT)
                                .boolAttr("required")
                                .tooltip(tip ->
                                    Demo.surface(tip.p(CssLength.rem(0.5)), CssLength.rem(0.375))
                                        .text("First and last name")))
                        .hint("As it appears on official documents.")
                        .error("Full name is required."),
                    Field.of(
                            "Work email",
                            Forms.input("email", InputType.EMAIL).boolAttr("required"))
                        .hint("We send build notifications here.")
                        .error("Enter a valid email address, e.g. ada@example.com."))
                .gap(CssLength.rem(1)))
        .code(
            "Field.of(\"Full name\", Forms.input(\"fullName\", InputType.TEXT)",
            "        .boolAttr(\"required\")",
            "        .tooltip(tip -> tip.text(\"First and last name\")))",
            "    .hint(\"As it appears on official documents.\")",
            "    .error(\"Full name is required.\");");
  }

  private static Demo textarea() {
    return Demo.of("textarea", "Auto-growing textarea")
        .summary(
            "The textarea grows with its content from a two-line minimum; no script resizes it.")
        .features("field-sizing: content", "lh unit")
        .example(Field.of("Release notes", Forms.textarea("notes", 2)))
        .code("Field.of(\"Release notes\", Forms.textarea(\"notes\", 2));");
  }

  private static Demo switches() {
    return Demo.of("switches", "Switch")
        .summary(
            "A checkbox with role=\"switch\", drawn as a track and sliding thumb with "
                + "appearance: none and a :checked state.")
        .features("role=\"switch\"", "appearance: none", ":checked")
        .example(Forms.switchField("Weekly digest", Forms.switchInput("notify_digest")))
        .code(
            "Forms.switchField(\"Weekly digest\", Forms.switchInput(\"notify_digest\"));",
            "Forms.switchField(\"Weekly digest\", Forms.switchInput(\"notify_digest\").initialChecked(true));");
  }

  private static Demo select() {
    return Demo.of("select", "Customizable select")
        .summary(
            "A real <select> opted into appearance: base-select: the button shows the chosen "
                + "option via <selectedcontent>, and the picker is styled like any popover.")
        .features("appearance: base-select", "::picker(select)", "<selectedcontent>")
        .example(
            Field.of(
                    "Deployment target",
                    Select.of("target")
                        .initialValue("cloud-run")
                        .option("cloud-run", "Cloud Run")
                        .option("gke", "Kubernetes Engine")
                        .option("edge", "Edge worker"))
                .hint("Where the compiled site is deployed."))
        .code(
            "Field.of(\"Deployment target\", Select.of(\"target\")",
            "    .initialValue(\"cloud-run\")",
            "    .option(\"cloud-run\", \"Cloud Run\")",
            "    .option(\"gke\", \"Kubernetes Engine\"));");
  }

  private static Demo actions() {
    return Demo.of("actions", "Actions")
        .summary(
            "Native buttons whose tone, surface, and size stay separate from disabled and busy.")
        .features("type=\"button\"", "disabled", "aria-busy", ":focus-visible")
        .example(
            Button.of("Save"),
            Button.of("Delete").tone(Tone.DANGER).disabled(),
            Button.of("Publishing").busy(),
            Button.of("Edit").size(Size.SM),
            Button.icon("Refresh", span().text("↻")))
        .code(
            "Button.of(\"Save\");",
            "Button.of(\"Delete\").tone(Tone.DANGER).disabled();",
            "Button.of(\"Publishing\").busy();",
            "Button.of(\"Edit\").size(Size.SM);",
            "Button.icon(\"Refresh\", span().text(\"↻\"));");
  }
}
