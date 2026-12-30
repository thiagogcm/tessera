package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.option;
import static dev.nthings.tessera.core.Elements.select;

import dev.nthings.tessera.components.ColorSchemeToggle.Choice;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.authoring.BundledBehavior;
import java.util.List;

/// Native scheme picker for a static page. Shares the saved preference, first-paint restoration and
/// cross-tab updates with [ColorSchemeToggle]. The browser supplies the default appearance. Use
/// [#CONTROL] to style the select inside its own scope.
public final class ColorSchemeSelect extends BuiltinScope<ColorSchemeSelect> {
  /// The native select.
  public static final ComponentPart<ColorSchemeSelect> CONTROL =
      new ComponentPart<>(":scope > select");

  private final String label;
  private String system = "System";
  private String light = "Light";
  private String dark = "Dark";
  private boolean animated;
  private List<Choice> order = List.of(Choice.values());

  /// Available choices in display order, starting with the default for this page.
  public ColorSchemeSelect choices(Choice... choices) {
    order = Choice.order(choices);
    return this;
  }

  private ColorSchemeSelect(String label) {
    super(ColorSchemeSelect::styles);
    this.label = label;
  }

  /// Creates a native picker with the supplied accessible name.
  public static ColorSchemeSelect of(String label) {
    return new ColorSchemeSelect(label);
  }

  /// Localizes the option text. The stored values stay independent of the labels.
  public ColorSchemeSelect labels(String system, String light, String dark) {
    this.system = system;
    this.light = light;
    this.dark = dark;
    return this;
  }

  /// Changes the scheme in a view transition as in [ColorSchemeToggle#animated()].
  public ColorSchemeSelect animated() {
    animated = true;
    return this;
  }

  @Override
  public ColorSchemeSelect self() {
    return this;
  }

  /// Hides the select until its script runs when a saved scheme was restored, because it would show
  /// the system option. It keeps its space, and stays visible on a page without scripts.
  private static void styles(ScopeStyle scope) {
    scope.select(
        ":root[data-color-scheme] :scope:not(:defined) > select",
        s -> s.css("visibility", "hidden"));
  }

  @Override
  TagElement expand(ViewContext context) {
    Choice.register(context, order);
    var picker = select().ariaLabel(label).attr("autocomplete", "off");
    for (var choice : order) {
      picker.child(
          option(
              choice.value(),
              switch (choice) {
                case SYSTEM -> system;
                case LIGHT -> light;
                case DARK -> dark;
              }));
    }
    var root = div().onlyIf(animated, el -> el.attr("data-animated", "")).child(picker);
    AuthoringAccess.get().tag(root).behavior = BundledBehavior.COLOR_SCHEME;
    return root;
  }
}
