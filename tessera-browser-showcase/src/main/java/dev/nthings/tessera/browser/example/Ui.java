package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Media;
import java.util.List;
import java.util.function.Consumer;

/// Pieces that several demos share.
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

  /// An ordered list named `name` with one item per entry.
  static TagElement log(String name, List<String> entries) {
    return Elements.ol().ariaLabel(name).children(entries.stream().map(Elements::li).toList());
  }

  /// Paints a time bar. Forced colors drop its background, so a border keeps it visible there.
  static TagElement paint(TagElement bar, CssColor color) {
    return bar.blockSize(CssLength.px(10))
        .bg(color)
        .on(
            Media.FORCED_COLORS,
            style -> style.borderBlockStart(Border.solid(CssLength.px(4), color)));
  }

  /// A select named `name` with the options `a`, `b` and `c`.
  static TagElement options(String name, boolean multiple) {
    var select =
        Elements.select()
            .attr("name", name)
            .onlyIf(multiple, element -> element.boolAttr("multiple"));
    for (var value : List.of("a", "b", "c")) {
      select.child(Elements.option(value, value));
    }
    return select;
  }
}
