package dev.nthings.tessera.internal.mount;

import dev.nthings.tessera.core.CustomElement;
import dev.nthings.tessera.internal.authoring.BundledBehavior;
import dev.nthings.tessera.internal.dom.WidgetDom;
import java.util.Objects;
import org.graalvm.webimage.api.JSObject;

/// Runs a `ColorSchemeToggle` or `ColorSchemeSelect`. Its host is a custom element, which the
/// static `tessera-color-scheme` script defines. On a page without that script, the first picker of
/// a root defines it.
final class ColorSchemeController extends WidgetController {
  static final CustomElement HOST = Objects.requireNonNull(BundledBehavior.COLOR_SCHEME.element());

  ColorSchemeController(JSObject node, MountedRoot root) {
    super(node, root);
    WidgetDom.defineColorScheme(node);
  }

  /// A render can rename the control after its first choice instead of the current one.
  @Override
  protected void update(WidgetBinding binding) {
    WidgetDom.syncColorScheme(node);
  }
}
