package dev.nthings.tessera.internal.mount;

import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.internal.authoring.ControlValues;
import dev.nthings.tessera.internal.dom.ControlCodec;
import dev.nthings.tessera.internal.dom.Dom;
import dev.nthings.tessera.internal.engine.ControlSemantics;
import dev.nthings.tessera.internal.engine.LinkedNode;
import java.util.ArrayList;
import java.util.List;
import org.graalvm.webimage.api.JSObject;
import org.jspecify.annotations.Nullable;

/// The native state of one mounted input, textarea or select: what the application binds, what the
/// browser owns, and the text an input method is composing.
///
/// A commit declares the control's next tag with [#placed] or [#patch], which read the native state
/// to keep. Once every sibling is in place, so the radios of a group settle first, it calls
/// [#restore] on all declared controls and then [#bind].
final class FormControl {
  private final JSObject node;
  private final List<JSObject> listeners = new ArrayList<>(3);
  private LinkedNode.Tag<LiveBehavior> tag;
  private boolean composing;

  /// The native state to restore for the properties that bindings leave to the browser, or `null`
  /// to apply only the bindings.
  private @Nullable JSObject retained;

  /// Listens for what the user changes on `node`. After an edit, a control with a bound property
  /// requests a render: the application may have accepted the edit, and a bound property it left
  /// unchanged reverts the control. Text controls also track IME composition, so a bound value
  /// waits for it to end. Browsers dispatch a composition's last `input` event while it is still
  /// composing, so an application that waits for the end would never see the committed text: one
  /// more `input` event follows the end.
  private FormControl(JSObject node, LinkedNode.Tag<LiveBehavior> tag, MountedRoot root) {
    this.node = node;
    this.tag = tag;
    listeners.add(
        Dom.listen(
            node,
            "input",
            _ -> {
              if (!bindings().isEmpty()) {
                root.invalidate();
              }
            }));
    if (tag.tag() != HtmlTag.SELECT) {
      listeners.add(Dom.listen(node, "compositionstart", _ -> composing = true));
      listeners.add(
          Dom.listen(
              node,
              "compositionend",
              _ -> {
                composing = false;
                Dom.dispatchInput(node);
              }));
    }
  }

  /// The control of a new element `node`, or `null` for an element without form state. Create it
  /// before the listeners of the application, which then run after its own.
  static @Nullable FormControl of(
      JSObject node, LinkedNode.Tag<LiveBehavior> tag, MountedRoot root) {
    return tag.tag() == HtmlTag.INPUT
            || tag.tag() == HtmlTag.TEXTAREA
            || tag.tag() == HtmlTag.SELECT
        ? new FormControl(node, tag, root)
        : null;
  }

  private ControlValues bindings() {
    return LiveBehavior.bindings(tag).controls();
  }

  /// Declares a control whose children exist. While `fallback`, the host of a first commit, still
  /// holds the fallback content, its control with the same id stands in for the previous instance,
  /// so the user's edits carry over as on a retained control.
  ///
  /// @return whether the control needs [#restore] and [#bind]
  boolean placed(@Nullable JSObject fallback) {
    var id = tag.attributes().get("id");
    var control = fallback == null || id == null ? null : Dom.find(fallback, id);
    retained = control == null ? null : Dom.captureFallbackControl(control, node);
    return pending();
  }

  /// Declares `next` before the patch can change the native state. `defaults` are the typed
  /// defaults of the retained element.
  ///
  /// @return whether the control needs [#restore] and [#bind]
  boolean patch(LinkedNode.Tag<LiveBehavior> next, LinkedNode.Defaults defaults) {
    var previous = bindings();
    tag = next;
    retained = keepsState(previous, defaults) ? Dom.captureControl(node) : null;
    return pending();
  }

  private boolean pending() {
    return retained != null || !bindings().isEmpty();
  }

  /// Whether the native state must return after the patch: a binding hands a property back to the
  /// browser, or the options of a browser-owned select with a typed default may change.
  private boolean keepsState(ControlValues previous, LinkedNode.Defaults defaults) {
    var next = bindings();
    if (tag.tag() == HtmlTag.SELECT) {
      return next.isEmpty() && (defaults.selection() || !previous.isEmpty());
    }
    return (previous.value() != null && next.value() == null)
        || (previous.checked() != null && next.checked() == null);
  }

  /// Restores browser-owned state. A bound property shows application state, so only the properties
  /// without a binding are restored.
  void restore() {
    var state = retained;
    retained = null;
    if (state != null) {
      var controls = bindings();
      Dom.restoreControl(
          node,
          state,
          controls.value() == null
              && ControlSemantics.hasEditableValue(tag.tag(), tag.attributes()),
          controls.checked() == null && ControlSemantics.isCheckable(tag.tag(), tag.attributes()));
    }
  }

  void bind() {
    var controls = bindings();
    var value = controls.value();
    if (value != null && !composing) {
      Dom.value(node, value);
    }
    var checked = controls.checked();
    if (checked != null) {
      Dom.checked(node, checked);
    }
    var selectedValues = controls.selectedValues();
    if (selectedValues != null) {
      Dom.selectValues(node, ControlCodec.values(selectedValues));
    }
  }

  void release() {
    listeners.forEach(Dom::release);
  }
}
