package dev.nthings.tessera.browser.visualization;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.event.Events;
import dev.nthings.tessera.core.TagHost;
import dev.nthings.tessera.visualization.LinkedSelection;

/// Marks of several views that preview one [LinkedSelection] on hover and focus. Activation and the
/// pinned selection stay with the caller.
///
/// ```java
/// var marks = new LinkedMarks<>(root, selection);
/// chart.child(at.place(marks.bind(bar, key))).child(at.place(marks.bind(link, key)));
/// ```
///
/// Clear the previews of the selection before a filter removes interactive marks.
public final class LinkedMarks<K> {
  private final BrowserRoot root;
  private final LinkedSelection<K> selection;

  /// Marks in views of `root` that share `selection`. A preview that changes the highlighted key
  /// renders the root.
  public LinkedMarks(BrowserRoot root, LinkedSelection<K> selection) {
    this.root = root;
    this.selection = selection;
  }

  /// Makes `mark` preview `key` while a mouse or pen is over it or it has focus. Installs the
  /// pointerenter, pointerleave, pointercancel, focus and blur handlers.
  public LiveElement bind(TagHost mark, K key) {
    return LiveElement.of(mark)
        .on(
            Events.POINTERENTER,
            event -> {
              if (!event.pointerType().equals("touch")) {
                preview(() -> selection.hover(key));
              }
            })
        .on(Events.POINTERLEAVE, _ -> preview(() -> selection.leave(key)))
        .on(Events.POINTERCANCEL, _ -> preview(() -> selection.leave(key)))
        .on(Events.FOCUS, _ -> preview(() -> selection.focus(key)))
        .on(Events.BLUR, _ -> preview(() -> selection.blur(key)));
  }

  private void preview(Runnable change) {
    var before = selection.highlighted();
    change.run();
    if (!before.equals(selection.highlighted())) {
      root.invalidate();
    }
  }
}
