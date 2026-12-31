package dev.nthings.tessera.internal.mount;

import dev.nthings.tessera.internal.dom.Dom;
import dev.nthings.tessera.internal.dom.WidgetDom;
import dev.nthings.tessera.internal.dom.WidgetDom.CopyState;
import org.graalvm.webimage.api.JSObject;
import org.jspecify.annotations.Nullable;

/// Copies the text of a `CopyButton` and announces the result beside it for a moment. The
/// browser-root counterpart of the static `tessera-copy` script.
final class CopyController extends WidgetController {
  private static final int FEEDBACK_MILLIS = 3000;

  private @Nullable JSObject timer;
  private boolean copying;
  private boolean disposed;

  CopyController(JSObject node, MountedRoot root) {
    super(node, root);
    listen(node, "click", this::copy);
  }

  private void copy(JSObject event) {
    if (Dom.flag(event, "defaultPrevented")) {
      return;
    }
    // The fallback of this root can bring the static script, which skips a click handled here.
    Dom.preventDefault(event);
    if (copying) {
      return;
    }
    copying = true;
    timer = Dom.cancel(timer);
    WidgetDom.copyState(node, CopyState.BUSY);
    Dom.copyText(
        WidgetDom.copyValue(node), () -> finish(CopyState.COPIED), _ -> finish(CopyState.FAILED));
  }

  private void finish(CopyState state) {
    copying = false;
    if (disposed) {
      return;
    }
    WidgetDom.copyState(node, state);
    timer =
        Dom.timeout(
            FEEDBACK_MILLIS,
            () -> root.run("Copy feedback", () -> WidgetDom.copyState(node, CopyState.IDLE)));
  }

  @Override
  protected void dispose() {
    disposed = true;
    timer = Dom.cancel(timer);
  }
}
