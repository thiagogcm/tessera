package dev.nthings.tessera.visualization;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// Shared application state for views of the same keyed data. A pinned detail survives pointer and
/// keyboard exploration. The most recent preview wins. Leaving one source restores the other. Keep
/// one instance per linked set of views and mutate it from handlers, never during rendering.
public final class LinkedSelection<K> {
  private K selected;
  private @Nullable K hover;
  private @Nullable K focus;
  private boolean keyboard;

  public LinkedSelection(K initial) {
    selected = Objects.requireNonNull(initial);
  }

  /// The key for the persistent inspector, even if a filter hides its mark.
  public K selected() {
    return selected;
  }

  /// The key for transient emphasis across views. Never changes the selection.
  public K highlighted() {
    if (focus != null && (keyboard || hover == null)) {
      return focus;
    }
    return hover == null ? selected : hover;
  }

  public void select(K key) {
    selected = Objects.requireNonNull(key);
  }

  public void hover(K key) {
    hover = Objects.requireNonNull(key);
    keyboard = false;
  }

  public void leave(K key) {
    if (key.equals(hover)) {
      hover = null;
    }
  }

  public void focus(K key) {
    focus = Objects.requireNonNull(key);
    keyboard = true;
  }

  public void blur(K key) {
    if (key.equals(focus)) {
      focus = null;
    }
  }

  /// Clear transient keys before removing a view or changing datasets.
  public void clearPreview() {
    hover = null;
    focus = null;
  }
}
