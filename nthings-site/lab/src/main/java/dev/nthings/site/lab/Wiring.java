package dev.nthings.site.lab;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.Events;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;

/// How a bench reacts to its reader. The layout is the same portable markup in both places: the
/// build wires nothing to it, and the browser puts Java handlers on the same elements.
public interface Wiring {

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

  /// The layout with handlers that render `root` again after each action.
  static LiveContent live(BrowserRoot root, Function<Wiring, IntoElement> layout) {
    return Live.compose(at ->
        layout.apply(
            new Wiring() {
              @Override
              public IntoElement press(TagElement control, Runnable action) {
                return at.place(
                    LiveElement.of(control)
                        .on(
                            Events.CLICK,
                            event -> {
                              event.stopPropagation();
                              root.update(action).run();
                            }));
              }

              @Override
              public IntoElement enhance(
                  TagElement host, BiFunction<BrowserRoot, LiveElement, LiveContent> bind) {
                return at.place(bind.apply(root, LiveElement.of(host)));
              }

              @Override
              public IntoElement edit(TagElement control, String value, Consumer<String> change) {
                return at.place(
                    LiveElement.of(control)
                        .bindValue(value)
                        .onValueChange(text -> root.update(() -> change.accept(text)).run()));
              }
            }));
  }

  /// Bind a gesture to the same host that the static page renders.
  default IntoElement enhance(
      TagElement host, BiFunction<BrowserRoot, LiveElement, LiveContent> bind) {
    return host;
  }

  /// `control`, running `action` when it is clicked and nothing around it.
  IntoElement press(TagElement control, Runnable action);

  /// A button that runs `action`, and is disabled while nothing can.
  default IntoElement button(TagElement control, Runnable action) {
    return press(control, action);
  }

  /// `control`, showing `value` and passing every edit to `change`.
  IntoElement edit(TagElement control, String value, Consumer<String> change);
}
