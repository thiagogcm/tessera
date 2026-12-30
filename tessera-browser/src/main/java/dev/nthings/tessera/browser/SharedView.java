package dev.nthings.tessera.browser;

import dev.nthings.tessera.core.IntoElement;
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
  IntoElement render(Controls controls);

  /// Portable markup for a static page or a mount fallback. No handlers or live objects are
  /// created.
  default IntoElement fallback() {
    return render((fallback, _) -> fallback.get());
  }

  /// A browser component. Its controls update the owning root in the original user gesture.
  default LiveComponent live() {
    return context -> {
      var root = context.root();
      return Live.compose(at -> render((_, live) -> at.place(live.apply(root))));
    };
  }

  /// Bindings for the current layout. Give corresponding controls the same scoped ID to hand focus
  /// from a fallback button to a different live control.
  @FunctionalInterface
  interface Controls {
    /// Select a different control or use native events, effects and specialized live components.
    /// The live callback receives a durable root for event handlers. It owns scheduling updates.
    IntoElement bind(
        Supplier<? extends IntoElement> fallback,
        Function<BrowserRoot, ? extends LiveContent> live);

    /// A native button, disabled until mounted. The action runs synchronously and requests a
    /// render.
    default IntoElement button(TagHost button, Runnable action) {
      return bind(
          () -> button.toTagElement().boolAttr("disabled"),
          root -> LiveElement.of(button).onClick(root.update(action)));
    }

    /// A labeled input, textarea or single select with an initial value in HTML and a controlled
    /// value after mount. Application state takes precedence over edits made before activation. Use
    /// an ordinary unbound field when the browser should retain those edits.
    default IntoElement input(TagHost field, String value, Consumer<String> change) {
      return bind(
          () -> field.toTagElement().initialValue(value),
          root -> LiveElement.of(field).bindValue(value).onValueChange(change));
    }
  }
}
