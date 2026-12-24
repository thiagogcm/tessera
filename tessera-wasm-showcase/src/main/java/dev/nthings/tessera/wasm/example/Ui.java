package dev.nthings.tessera.wasm.example;

import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.wasm.LiveElement;
import java.util.List;
import java.util.function.Consumer;

/// Controls several demos share.
final class Ui {

  private Ui() {}

  /// A [Button] labelled `label` that runs `onClick` when clicked.
  static LiveElement button(String label, Runnable onClick) {
    return button(Button.of(label), onClick);
  }

  /// `button`'s element, running `onClick` when clicked.
  static LiveElement button(Button button, Runnable onClick) {
    return LiveElement.of(button).onClick(onClick);
  }

  /// A labelled checkbox bound to `checked`. The edit passed to `onChange` renders the root.
  static LiveElement checkbox(String label, boolean checked, Consumer<Boolean> onChange) {
    return LiveElement.of(Elements.label())
        .child(
            LiveElement.of(Elements.input(InputType.CHECKBOX))
                .bindChecked(checked)
                .onCheckedChange(onChange))
        .text(label);
  }

  /// A select named `name` with the options `a`, `b` and `c`.
  static TagElement options(String name, boolean multiple) {
    var select =
        Elements.select()
            .attr("name", name)
            .onlyIf(multiple, element -> element.boolAttr("multiple"));
    for (var value : List.of("a", "b", "c")) {
      select.child(Elements.option(value, value).key(value));
    }
    return select;
  }
}
