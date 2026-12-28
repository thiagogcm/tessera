package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.ControlEvent;
import dev.nthings.tessera.browser.ControlState;
import dev.nthings.tessera.browser.EventType;
import dev.nthings.tessera.browser.Events;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.LiveField;
import dev.nthings.tessera.components.Field;
import dev.nthings.tessera.components.Forms;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import java.time.Duration;
import java.util.List;
import java.util.function.Consumer;

/// A profile form whose controls are bound to Java state and previewed as they change. Locking the
/// form rejects edits without a render, as an application that only re-renders on change does. Text
/// waits for IME composition to end before it is accepted. The form autosaves every minute, which
/// re-renders it while the user keeps editing.
final class ControlledFormDemo {
  private String text = "Initial text";
  private String notes = "Initial notes";
  private boolean checked = true;
  private String choice = "b";
  private List<String> choices = List.of("a", "c");
  private boolean controlled = true;
  private boolean locked;
  private int autosaves;
  private boolean usernameInvalid;

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new ControlledFormDemo()::view);
  }

  private LiveContent view(LiveContext context) {
    var root = context.root();
    return LiveElement.of(
            Elements.section()
                .ariaLabel("Profile")
                .children(
                    Elements.h2().text("Profile"),
                    Elements.p()
                        .role(Role.STATUS)
                        .ariaLabel("Preview")
                        .text(
                            "Text: "
                                + text
                                + "; notes: "
                                + notes
                                + "; checked: "
                                + checked
                                + "; choice: "
                                + choice
                                + "; choices: "
                                + String.join(",", choices)),
                    Elements.p().text("Autosaved " + autosaves + " times")))
        .children(
            Live.effect(
                "autosave",
                services -> services.interval(Duration.ofMinutes(1), () -> autosaves++)),
            Ui.checkbox("Lock form", locked, value -> locked = value),
            Ui.checkbox(
                "Let the browser own the fields", !controlled, value -> controlled = !value),
            Ui.button("Clear form", root.update(this::clear)),
            fields(root));
  }

  private LiveContent fields(BrowserRoot root) {
    var username =
        LiveField.of(
            Field.of("Username", Forms.input("username", InputType.TEXT))
                .hint("Shown on your public profile")
                .validation(usernameInvalid, "Use at least 3 characters"),
            control ->
                control.on(
                    Events.INPUT,
                    event -> {
                      var invalid = event.control().value().length() < 3;
                      if (invalid != usernameInvalid) {
                        root.update(() -> usernameInvalid = invalid).run();
                      }
                    }));
    return LiveElement.of(Elements.form().ariaLabel("Profile form"))
        .children(
            field(
                "Controlled text",
                Forms.input("controlled-text", InputType.TEXT).initialValue("Default text"),
                Events.INPUT,
                edit(root, state -> text = state.value()),
                control -> control.bindValue(text)),
            field(
                "Controlled notes",
                Elements.textarea().attr("name", "controlled-notes").initialValue("Default notes"),
                Events.INPUT,
                edit(root, state -> notes = state.value()),
                control -> control.bindValue(notes)),
            field(
                "Controlled check",
                Elements.input(InputType.CHECKBOX)
                    .attr("name", "controlled-check")
                    .initialChecked(true),
                Events.CHANGE,
                edit(root, state -> checked = state.checked()),
                control -> control.bindChecked(checked)),
            field(
                "Controlled choice",
                Ui.options("choice", false).initialValue("a"),
                Events.CHANGE,
                edit(root, state -> choice = state.value()),
                control -> control.bindValue(choice)),
            field(
                "Controlled choices",
                Ui.options("choices", true).initialSelectedValues(List.of("b")),
                Events.CHANGE,
                edit(root, state -> choices = state.selectedValues()),
                control -> control.bindSelectedValues(choices)),
            username)
        .child(Elements.button().attr("type", "reset").text("Reset to defaults"));
  }

  /// Applies an accepted edit and renders it. A locked form, or text still being composed, is
  /// ignored without a render.
  private Consumer<ControlEvent> edit(BrowserRoot root, Consumer<ControlState> apply) {
    return event -> {
      var state = event.control();
      if (!locked && !state.composing()) {
        apply.accept(state);
        root.invalidate();
      }
    };
  }

  /// A labelled `control` that reports `event` to `edit`, and that `bind` binds to Java state
  /// unless the browser owns the fields.
  private LiveContent field(
      String label,
      TagElement control,
      EventType<ControlEvent> event,
      Consumer<ControlEvent> edit,
      Consumer<LiveElement> bind) {
    return LiveField.of(
        Field.of(label, control),
        live -> {
          live.on(event, edit);
          if (controlled) {
            bind.accept(live);
          }
        });
  }

  private void clear() {
    text = "";
    notes = "";
    checked = false;
    choice = "c";
    choices = List.of();
  }
}
