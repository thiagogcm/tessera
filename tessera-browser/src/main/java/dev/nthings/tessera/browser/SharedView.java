package dev.nthings.tessera.browser;

import dev.nthings.tessera.browser.event.Events;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.TagHost;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/// One layout that a document can publish and a browser root can mount. Build a fresh layout on
/// each call. Keep state on the view and give the publication and each mount their own instance.
/// Only the selected side of a binding runs. Native links and uncontrolled fields need no binding.
///
/// ```java
/// SharedView counter = controls -> Elements.section(
///     Elements.p("Count: " + count),
///     controls.button(Elements.button("Increment"), () -> count++));
/// ```
@FunctionalInterface
public interface SharedView {
  /// Compose controls inside ordinary portable components. Use the controls only during this call.
  Content render(Controls controls);

  /// Portable markup for a static page or a mount fallback. No handlers or live objects are
  /// created.
  default Content fallback() {
    return fallback(Elements.empty());
  }

  /// Supplies the launcher or other static content for [Controls#status]. The application can
  /// assemble this part with document-only APIs without capturing them in its browser entry.
  default Content fallback(Content starter) {
    return render(
        new Controls() {
          @Override
          public Content bind(
              Supplier<? extends Content> fallback, Function<BrowserRoot, ? extends Content> live) {
            return fallback.get();
          }

          @Override
          public Content status(Supplier<? extends Content> active) {
            return starter;
          }
        });
  }

  /// A browser component. Its controls update the owning root in the original user gesture.
  default LiveComponent live() {
    return context -> {
      var root = context.root();
      return render((_, live) -> live.apply(root));
    };
  }

  /// Starts setup after the first successful commit. The same key keeps its services and cleanups
  /// across renders, following [Live#effect]. Use one view instance per mount.
  default LiveComponent live(String key, Effect setup) {
    var view = live();
    return _ -> Elements.fragment(view, Live.effect(key, setup));
  }

  /// Bindings for the current layout. Give corresponding controls the same scoped ID to hand focus
  /// from a fallback button to a different live control.
  @FunctionalInterface
  interface Controls {
    /// Select a different control or use native events, effects and specialized live components.
    /// The live callback receives a durable root for event handlers. It owns scheduling updates.
    Content bind(
        Supplier<? extends Content> fallback, Function<BrowserRoot, ? extends Content> live);

    /// The starter passed to [SharedView#fallback(Content)], or nothing for a plain fallback. Only
    /// the browser builds the active status.
    default Content status(Supplier<? extends Content> active) {
      return active.get();
    }

    /// Replace a starter with a controlled field or button on activation. Both sides get the same
    /// reference so focus follows the original control if the visitor stayed there.
    default Handoff handoff(ElementRef target, Supplier<? extends TagHost> starter) {
      return new Handoff(this, target, starter);
    }

    /// A native button, disabled until mounted. The action runs synchronously and requests a
    /// render.
    default Content button(TagHost button, Runnable action) {
      return bind(
          () -> button.toTagElement().boolAttr("disabled"),
          root -> LiveElement.of(button).onClick(root.update(action)));
    }

    /// A labeled input, textarea or single select with an initial value in HTML and a controlled
    /// value after mount. Application state takes precedence over edits made before activation. Use
    /// an ordinary unbound field when the browser should retain those edits. Text composition
    /// delivers its final value when the input method commits.
    default Content input(TagHost field, String value, Consumer<String> change) {
      return bind(
          () -> field.toTagElement().initialValue(value),
          _ ->
              LiveElement.of(field)
                  .bindValue(value)
                  .on(
                      Events.INPUT,
                      event -> {
                        var state = event.control();
                        if (!state.composing()) {
                          change.accept(state.value());
                        }
                      }));
    }
  }

  /// A single control that replaces an activation button. Build a new one for each position.
  final class Handoff {
    private final Controls controls;
    private final ElementRef target;

    private Handoff(Controls controls, ElementRef target, Supplier<? extends TagHost> starter) {
      this.controls =
          (_, live) -> controls.bind(() -> starter.get().toTagElement().id(target), live);
      this.target = target;
    }

    /// A button using the same gesture and update policy as [Controls#button].
    public Content button(TagHost button, Runnable action) {
      return controls.button(() -> button.toTagElement().id(target), action);
    }

    /// A controlled input, textarea or select using [Controls#input] semantics.
    public Content input(TagHost field, String value, Consumer<String> change) {
      return controls.input(() -> field.toTagElement().id(target), value, change);
    }
  }
}
