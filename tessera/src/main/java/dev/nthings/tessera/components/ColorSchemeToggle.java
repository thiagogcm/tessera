package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.div;

import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.authoring.BundledBehavior;
import dev.nthings.tessera.internal.components.Icons;

/// Icon button that cycles the page's color scheme through system, light and dark, and remembers
/// the choice in `localStorage` for every page of the site. Create one with [#of()] and place it in
/// the site header.
///
/// The choice is the `data-color-scheme` attribute of `<html>`, `light` or `dark`, or none for the
/// system preference; the stylesheet sets `color-scheme` from it, so every token follows. In a
/// static document the toggle's script switches the scheme, and a short inline script in `<head>`
/// restores the saved choice before first paint, so a page without the toggle keeps the system
/// scheme. The button shows a monitor, sun or moon for the current choice and is named for it, as
/// in `Color scheme: dark`.
public final class ColorSchemeToggle extends BuiltinScope<ColorSchemeToggle> {

  private boolean animated;

  private ColorSchemeToggle() {}

  /// Creates a toggle.
  public static ColorSchemeToggle of() {
    return new ColorSchemeToggle();
  }

  @Override
  public ColorSchemeToggle self() {
    return this;
  }

  /// Changes the scheme in a view transition of type `color-scheme`, unless the visitor prefers
  /// reduced motion. The whole page takes part as one picture, without the elements a
  /// [dev.nthings.tessera.core.TransitionKey] pairs between pages, and fades by default. A site can
  /// style `:active-view-transition-type(color-scheme)::view-transition-new(root)` in its document
  /// styles for another effect.
  public ColorSchemeToggle animated() {
    this.animated = true;
    return this;
  }

  @Override
  TagElement expand(ViewContext context) {
    var icons =
        Elements.fragment(
            Icons.monitor().attr("class", "scheme-icon scheme-system"),
            Icons.sun().attr("class", "scheme-icon scheme-light"),
            Icons.moon().attr("class", "scheme-icon scheme-dark"));
    var root = div().inlineFlex().child(Button.icon("Color scheme: system", icons));
    if (animated) {
      root.attr("data-animated", "");
    }
    AuthoringAccess.tag(root).behavior = BundledBehavior.COLOR_SCHEME;
    return root;
  }

  @Override
  void configureScope(ScopeStyle scope) {
    scope
        .select(":scope .scheme-icon", s -> s.hidden())
        .select(
            ":root:not([data-color-scheme=\"light\"],[data-color-scheme=\"dark\"]) :scope"
                + " .scheme-system,"
                + ":root[data-color-scheme=\"light\"] :scope .scheme-light,"
                + ":root[data-color-scheme=\"dark\"] :scope .scheme-dark",
            s -> s.block());
  }
}
