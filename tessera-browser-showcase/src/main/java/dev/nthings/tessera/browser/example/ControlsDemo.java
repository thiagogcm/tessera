package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.components.ColorSchemeSelect;
import dev.nthings.tessera.components.ColorSchemeToggle;
import dev.nthings.tessera.components.CopyButton;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.css.Background;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssImage;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.ImageLayer;

/// Portable controls that work the same in static HTML and in a live root: a copy button, whose
/// text follows the state here, and both color scheme pickers. The link and the image name pages
/// and files from the site root.
final class ControlsDemo {
  static final String MARK = "/mark.svg";

  private int order = 1;
  private boolean picker;

  private ControlsDemo() {}

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new ControlsDemo()::view);
  }

  /// The first view as static HTML. Its color scheme picker brings the script that restores the
  /// saved choice before the first paint.
  static IntoElement fallback() {
    return content(1);
  }

  private LiveContent view(LiveContext context) {
    var root = context.root();
    return LiveElement.of(Elements.section().ariaLabel("Controls").child(content(order)))
        .child(picker ? ColorSchemeSelect.of("Theme") : Elements.empty())
        .child(Ui.button("Next order", root.update(() -> order++)))
        .child(Ui.button("Choose from a list", root.update(() -> picker = true)));
  }

  private static IntoElement content(int order) {
    return Elements.fragment(
        CopyButton.of("order " + order).label("Copy order"),
        ColorSchemeToggle.of(),
        Elements.a("/guide/", "Read the guide"),
        Elements.div()
            .role(Role.IMG)
            .ariaLabel("Tessera mark")
            .inlineSize(CssLength.px(24))
            .blockSize(CssLength.px(24))
            .background(
                Background.over(
                    CssColor.transparent(), ImageLayer.of(CssImage.url(MARK)).cover())));
  }
}
