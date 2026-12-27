package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.div;

import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.Tone;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.authoring.BundledBehavior;
import dev.nthings.tessera.internal.components.Icons;
import org.jspecify.annotations.Nullable;

/// Icon button that cycles the page's color scheme through system, light and dark, and remembers
/// the choice in `localStorage` for every page of the site. Create one with [#of()] and place it in
/// the site header.
///
/// The choice is the `data-color-scheme` attribute of `<html>`, `light` or `dark`, or none for the
/// system preference; the stylesheet sets `color-scheme` from it, so every token follows. In a
/// static document the toggle's script switches the scheme, and a short inline script in `<head>`
/// restores the saved choice before first paint, so a page with neither this toggle nor a
/// [ColorSchemeSelect] keeps the system scheme. The button shows a monitor, sun or moon for the
/// current choice and is named for it, as in `Color scheme: dark`.
public final class ColorSchemeToggle extends CustomizableScope<ColorSchemeToggle> {

  /// Control of this ColorSchemeToggle.
  public static final ComponentPart<ColorSchemeToggle> CONTROL =
      new ComponentPart<>(":scope > button");

  /// Available scheme choices in activation order.
  public enum Choice {
    SYSTEM,
    LIGHT,
    DARK
  }

  private @Nullable Slot<Choice> choiceSlot;

  /// Supplies the visible content for each choice. The script updates the button's name.
  public ColorSchemeToggle choiceContent(Slot<Choice> slot) {
    choiceSlot = slot;
    return this;
  }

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
    var label = "Color scheme: system";
    var control =
        choiceSlot == null
            ? Button.icon(label, icons)
            : Button.of(
                    label,
                    choice(choiceSlot, Choice.SYSTEM, "scheme-system"),
                    choice(choiceSlot, Choice.LIGHT, "scheme-light"),
                    choice(choiceSlot, Choice.DARK, "scheme-dark"))
                .tone(Tone.NEUTRAL)
                .variant(Variant.GHOST);
    var root =
        div()
            .onlyIf(styled(), el -> el.inlineFlex())
            .child(control.onlyIf(!styled(), Button::unstyled));
    if (animated) {
      root.attr("data-animated", "");
    }
    AuthoringAccess.tag(root).behavior = BundledBehavior.COLOR_SCHEME;
    return root;
  }

  private static TagElement choice(Slot<Choice> slot, Choice choice, String name) {
    return Elements.span()
        .attr("class", "scheme-icon " + name)
        .ariaHidden(true)
        .child(slot.render(choice));
  }

  @Override
  void configureTheme(ScopeStyle scope) {}

  @Override
  void configureBehavior(ScopeStyle scope) {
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
