package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.SharedView;
import dev.nthings.tessera.browser.event.Events;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import java.util.List;

/// A browser-owned form declared with portable initial values. The static form route compiles the
/// same form, so both submit the same data. Each edit is reported to Java, which re-renders the
/// form around the user's values; replacing the form applies the other set of defaults.
final class DefaultsDemo implements SharedView {
  private boolean alternate;
  private int generation;
  private String lastChange = "none";

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new DefaultsDemo()::view);
  }

  private LiveContent view(LiveContext context) {
    var root = context.root();
    return LiveElement.of(Elements.section().ariaLabel("Defaults"))
        .child(Elements.p().role(Role.STATUS).text("Last change: " + lastChange))
        .child(
            Ui.button(
                "Replace with alternate defaults",
                root.update(() -> {
                  alternate = !alternate;
                  generation++;
                })))
        .child(live().key("form-" + generation));
  }

  @Override
  public IntoElement render(Controls controls) {
    return Elements.form()
        .ariaLabel("Defaults form")
        .children(
            Elements.input(InputType.HIDDEN)
                .attr("name", "serialized")
                .initialValue("a\r\nb\rc" + (char) 0 + "d"),
            Elements.button().attr("type", "reset").text("Reset browser defaults"),
            reported(
                controls,
                "text",
                Elements.input(InputType.TEXT)
                    .ariaLabel("Default text")
                    .initialValue(alternate ? "Replacement" : "Portable <value>")),
            reported(
                controls,
                "notes",
                Elements.textarea()
                    .ariaLabel("Default notes")
                    .initialValue(alternate ? "Replacement notes" : "\r\nPortable & notes")),
            reported(
                controls,
                "check",
                Elements.input(InputType.CHECKBOX)
                    .ariaLabel("Default check")
                    .initialChecked(!alternate)),
            radio("one", !alternate),
            radio("two", alternate),
            Ui.options("choice", false)
                .ariaLabel("Default choice")
                .initialValue(alternate ? "c" : "b"),
            reported(
                controls,
                "choices",
                Ui.options("choices", true)
                    .ariaLabel("Default choices")
                    .initialSelectedValues(alternate ? List.of("b") : List.of("a", "c"))));
  }

  /// `control`, submitted as `name`, whose edits Java hears about without owning its value.
  private IntoElement reported(Controls controls, String name, TagElement control) {
    control.attr("name", name);
    return controls.bind(
        () -> control,
        root ->
            LiveElement.of(control)
                .on(
                    Events.INPUT,
                    _ -> {
                      lastChange = name;
                      root.invalidate();
                    }));
  }

  private static TagElement radio(String value, boolean checked) {
    return Elements.input(InputType.RADIO)
        .attr("name", "radio")
        .attr("value", value)
        .ariaLabel("Default radio " + value)
        .initialChecked(checked);
  }
}
