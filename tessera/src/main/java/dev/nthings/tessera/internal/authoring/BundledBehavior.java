package dev.nthings.tessera.internal.authoring;

import dev.nthings.tessera.core.CustomElement;
import org.jspecify.annotations.Nullable;

/// Backend-facing: the static behaviors bundled with the library. Each constant is the only
/// definition of one: the script that implements it, the host that script upgrades and when it must
/// run. A widget declares the behavior on its host during portable expansion, which emits that host
/// as the custom element; the static compiler contributes the script once per page. A browser root
/// loads no scripts. It runs [#TOOLTIP], [#COPY] and [#COLOR_SCHEME] itself, live widget adapters
/// request plain hosts without a bundled behavior, and any other raw portable placement keeps its
/// readable fallback.
public enum BundledBehavior {
  /// Panel selection and keyboard focus for `components.ContentTabs`.
  TABS("tessera-tabs", Host.AUTONOMOUS, false),
  /// Focus return for the items of `components.Dropdown`: a dialog opened from the hidden menu
  /// gives focus back to the menu's button.
  MENU("tessera-menu", Host.AUTONOMOUS, false),
  /// Result filtering and selection for `components.SearchPalette`, whose host is a `<dialog>`.
  SEARCH("tessera-search", Host.BUILT_IN, false),
  /// The saved light or dark choice of `components.ColorSchemeToggle` and
  /// `components.ColorSchemeSelect`, which the script restores before the first paint.
  COLOR_SCHEME("tessera-color-scheme", Host.AUTONOMOUS, true),
  /// Hover, focus and Escape for elements with a tooltip, which the script finds by attribute.
  TOOLTIP("tessera-tooltip", Host.PLAIN, false),
  /// Clipboard copy and live-region feedback for `components.CopyButton`.
  COPY("tessera-copy", Host.PLAIN, false),
  /// External previous/next invoker commands for `components.Carousel`.
  CAROUSEL("tessera-carousel", Host.PLAIN, false);

  /// What the script upgrades.
  private enum Host {
    /// The host is emitted as the custom element the script defines.
    AUTONOMOUS,
    /// The host keeps its tag, which the script customizes through the `is` attribute.
    BUILT_IN,
    /// The script defines no element.
    PLAIN
  }

  private final String script;
  private final Host host;
  private final boolean blocksRendering;

  BundledBehavior(String script, Host host, boolean blocksRendering) {
    this.script = script;
    this.host = host;
    this.blocksRendering = blocksRendering;
  }

  /// The name of the script, which is also the name of the element it defines, if any.
  public String script() {
    return script;
  }

  /// Whether the page must not paint before the script has run.
  public boolean blocksRendering() {
    return blocksRendering;
  }

  /// The element that replaces the host's tag, or null when the host keeps it.
  public @Nullable CustomElement element() {
    return host == Host.AUTONOMOUS ? new CustomElement(script) : null;
  }

  /// The `is` attribute of the host, or null for none.
  public @Nullable String is() {
    return host == Host.BUILT_IN ? script : null;
  }
}
