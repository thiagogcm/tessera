package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.div;

import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Tone;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.authoring.BundledBehavior;
import dev.nthings.tessera.internal.authoring.SchemePolicy;
import dev.nthings.tessera.internal.components.Icons;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/// Icon button that cycles the page's color scheme (system, light and dark by default) and
/// remembers the choice in `localStorage` for every page of the site. Create one with [#of()] and
/// place it in the site header.
///
/// The choice is the `data-color-scheme` attribute of `<html>`, `light` or `dark`, or none for the
/// system preference; the stylesheet sets `color-scheme` from it, so every token follows. In a
/// static document the toggle's script switches the scheme and restores the saved choice before the
/// first paint, so a page with neither this toggle nor a [ColorSchemeSelect] keeps the system
/// scheme. In a browser root the toggle works the same, and restores the choice once it is mounted.
/// The button shows a monitor, sun or moon for the current choice and is named for it, as in `Color
/// scheme: dark`.
public final class ColorSchemeToggle extends CustomizableScope<ColorSchemeToggle> {

  /// Control of this ColorSchemeToggle.
  public static final ComponentPart<ColorSchemeToggle> CONTROL =
      new ComponentPart<>(":scope > button");

  /// Available scheme choices in activation order.
  public enum Choice {
    SYSTEM,
    LIGHT,
    DARK;

    String value() {
      return name().toLowerCase(Locale.ROOT);
    }

    static List<Choice> order(Choice[] choices) {
      var order = List.of(choices);
      if (order.size() < 2 || order.stream().distinct().count() != order.size()) {
        throw new IllegalArgumentException(
            "Choose at least two distinct schemes, with no duplicates");
      }
      return order;
    }

    /// The host of a picker that offers `order`: what its script reads apart from the control.
    static TagElement host(ViewContext context, List<Choice> order, boolean animated) {
      context
          .state(SchemePolicy.KEY)
          .register(context, order.stream().map(Choice::value).collect(Collectors.joining(" ")));
      var host = div().onlyIf(animated, el -> el.boolAttr("data-animated"));
      AuthoringAccess.get().tag(host).behavior = BundledBehavior.COLOR_SCHEME;
      return host;
    }
  }

  private List<Choice> order = List.of(Choice.values());
  private @Nullable Function<Choice, String> actionLabel;

  /// Available schemes in activation order. The first is the default without a saved choice.
  public ColorSchemeToggle choices(Choice... choices) {
    order = Choice.order(choices);
    return this;
  }

  /// Names the action by its destination, for example "Switch to light". By default the accessible
  /// name identifies the current choice.
  public ColorSchemeToggle actionLabel(Function<Choice, String> label) {
    this.actionLabel = label;
    return this;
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
  /// [dev.nthings.tessera.css.TransitionKey] pairs between pages, and fades by default. A site can
  /// style `:active-view-transition-type(color-scheme)::view-transition-new(root)` in its document
  /// styles for another effect.
  public ColorSchemeToggle animated() {
    this.animated = true;
    return this;
  }

  @Override
  TagElement expand(ViewContext context) {
    var root = Choice.host(context, order, animated);
    var icons = Elements.fragment();
    var slot = choiceSlot;
    var action = actionLabel;
    String label = "";
    for (int i = 0; i < order.size(); i++) {
      var current = order.get(i);
      var next = order.get((i + 1) % order.size());
      var text = action == null ? "Color scheme: " + current.value() : action.apply(next);
      if (text.isBlank()) {
        throw new IllegalArgumentException("A scheme action needs an accessible name");
      }
      if (i == 0) {
        label = text;
      }
      root.attr("data-label-" + current.value(), text);
      var name = "scheme-" + current.value();
      if (slot == null) {
        var icon =
            switch (current) {
              case SYSTEM -> Icons.monitor();
              case LIGHT -> Icons.sun();
              case DARK -> Icons.moon();
            };
        icons.child(icon.attr("class", "scheme-icon " + name));
      } else {
        icons.child(choice(slot, current, name));
      }
    }
    var control =
        slot == null
            ? Button.icon(label, icons)
            : Button.of(label, icons).tone(Tone.NEUTRAL).variant(Variant.GHOST);
    return root.child(control.onlyIf(!styled(), Button::unstyled));
  }

  private static TagElement choice(Slot<Choice> slot, Choice choice, String name) {
    return Elements.span()
        .attr("class", "scheme-icon " + name)
        .ariaHidden(true)
        .child(slot.render(choice));
  }

  @Override
  void configureTheme(ComponentStyle<ColorSchemeToggle> scope) {
    scope.root(s -> s.inlineFlex());
  }

  @Override
  void configureBehavior(ComponentStyle<ColorSchemeToggle> scope) {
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
