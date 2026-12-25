package dev.nthings.site.lab;

import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import java.util.function.Consumer;

/// How the bench reacts to its reader. The layout is the same portable markup in both places: the
/// build wires nothing to it, and the browser puts Java handlers on the same elements.
interface Wiring {

  /// The page before the library runs: plain markup.
  Wiring INERT =
      new Wiring() {
        @Override
        public IntoElement press(TagElement control, Runnable action) {
          return control;
        }

        @Override
        public IntoElement button(TagElement control, Runnable action) {
          return control.boolAttr("disabled");
        }

        @Override
        public IntoElement edit(TagElement control, String value, Consumer<String> change) {
          return control;
        }
      };

  /// `control`, running `action` when it is clicked and nothing around it.
  IntoElement press(TagElement control, Runnable action);

  /// A button that runs `action`, and is disabled while nothing can.
  default IntoElement button(TagElement control, Runnable action) {
    return press(control, action);
  }

  /// `control`, showing `value` and passing every edit to `change`.
  IntoElement edit(TagElement control, String value, Consumer<String> change);
}
