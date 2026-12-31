package dev.nthings.tessera.browser;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import org.graalvm.webimage.api.JSObject;
import org.jspecify.annotations.Nullable;

/// State and native resources owned by one mounted widget host. The reconciler creates a controller
/// from the committed host and its binding, so a constructor installs listeners and reads the first
/// binding; [#update] follows at once and after every commit that retains the host.
abstract class WidgetController {
  final JSObject node;
  final BrowserRoot root;
  private final List<JSObject> listeners = new ArrayList<>();

  WidgetController(JSObject node, BrowserRoot root) {
    this.node = node;
    this.root = root;
  }

  /// Runs before each commit patches the DOM, while the previous references still hold.
  void beforePatch() {}

  /// Applies the latest binding. It runs on every commit, so it should return early when nothing it
  /// drives changed.
  void update(WidgetBinding binding) {}

  /// Listens on `target` until the controller closes.
  final void listen(JSObject target, String type, Consumer<JSObject> handler) {
    listeners.add(listener(target, type, handler));
  }

  /// Listens on `target` until the caller releases the result.
  final JSObject listener(JSObject target, String type, Consumer<JSObject> handler) {
    return Dom.listen(
        target,
        type,
        event -> root.run("Widget '" + type + "' handler", () -> handler.accept(event)));
  }

  /// The item whose element has focus, or `null`. Call it from [#beforePatch] to remember focus
  /// before the patch can move or replace the element.
  final <T> @Nullable T focusedItem(List<T> items, Function<T, JSObject> element) {
    var active = Dom.activeElement();
    return WidgetDom.contains(node, active) ? itemAt(items, element, active) : null;
  }

  /// The item whose element is `target`, or `null`.
  static <T> @Nullable T itemAt(
      List<T> items, Function<T, JSObject> element, @Nullable JSObject target) {
    for (var item : items) {
      if (Dom.same(element.apply(item), target)) {
        return item;
      }
    }
    return null;
  }

  /// The item [#focusedItem] remembered, when an update should return focus to its replacement: its
  /// element still has focus, or the patch left focus on the document.
  static <T> @Nullable T focusToRestore(@Nullable T before, Function<T, JSObject> element) {
    if (before == null) {
      return null;
    }
    var active = Dom.activeElement();
    return Dom.same(element.apply(before), active) || Dom.noFocus(active) ? before : null;
  }

  final void close() {
    listeners.forEach(Dom::release);
    dispose();
  }

  void dispose() {}
}
