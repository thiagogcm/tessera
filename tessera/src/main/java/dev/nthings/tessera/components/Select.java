package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.button;
import static dev.nthings.tessera.core.Elements.label;
import static dev.nthings.tessera.core.Elements.selectedcontent;
import static dev.nthings.tessera.core.Elements.span;

import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Appearance;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Tokens;
import java.util.List;

/// Customizable `<select>`: where the browser supports customizable selects, the library styles its
/// button and open list; other browsers show their native list. Create one with [#of(String)], add
/// options, and wrap it with [Field#of(String, Select)] to label it.
///
/// Without a [#scopeId(String)], the compiler numbers instances `select-<n>`.
public final class Select extends BuiltinScope<Select> {

  /// The open picker in supporting browsers.
  public static final ComponentPart<Select> PICKER = new ComponentPart<>(":scope::picker(select)");

  /// Each option, including grouped options.
  public static final ComponentPart<Select> OPTION = new ComponentPart<>(":scope option");

  /// The selected option indicator.
  public static final ComponentPart<Select> CHECKMARK =
      new ComponentPart<>(":scope option::checkmark");

  /// The closed control’s picker icon.
  public static final ComponentPart<Select> ICON = new ComponentPart<>(":scope::picker-icon");

  /// An option's submitted `value` and visible `label`, for [Select#optgroup(String, List)].
  public record Option(String value, String label) {}

  private final TagElement select;

  private Select(String name) {
    super(Select::styles);
    select =
        Elements.select()
            .attr("name", name)
            .child(
                button()
                    .child(span().visuallyHidden().text("Select " + name))
                    .child(selectedcontent()));
  }

  /// Creates an empty select submitted as `name`.
  public static Select of(String name) {
    return new Select(name);
  }

  /// Selects the first option whose value matches on insertion and native form reset. Use ordinary
  /// options with this default so there is one source of initial selection.
  public Select initialValue(String value) {
    select.initialValue(value);
    return this;
  }

  /// Adds an option submitting `value` and showing `label`.
  public Select option(String value, String label) {
    select.child(Elements.option(value, label));
    return this;
  }

  /// Adds a labelled group with the given options in order.
  public Select optgroup(String label, Option... options) {
    return optgroup(label, List.of(options));
  }

  /// Adds an `<optgroup>` labelled `label` holding `options`.
  public Select optgroup(String label, List<Option> options) {
    var group = Elements.optgroup(label);
    options.forEach(option -> group.child(Elements.option(option.value(), option.label())));
    select.child(group);
    return this;
  }

  /// The underlying `<select>`, for label and description wiring.
  TagElement control() {
    return select;
  }

  @Override
  public Select self() {
    return this;
  }

  @Override
  TagElement expand(ViewContext context) {
    return select;
  }

  private static void styles(ScopeStyle scope) {
    scope
        .root(s -> Forms.controlChrome(s.appearance(Appearance.BASE_SELECT)).cursor(Cursor.POINTER))
        .select(
            PICKER.selector(),
            s ->
                s.styles(Overlays.PANEL)
                    .appearance(Appearance.BASE_SELECT)
                    .rounded(Tokens.RADIUS_LG)
                    .p(Tokens.SPACE_1_5))
        .select(
            OPTION.selector(),
            s ->
                s.px(Tokens.SPACE_3)
                    .py(Tokens.SPACE_2)
                    .rounded(Tokens.RADIUS_MD)
                    .textColor(Tokens.TEXT_PRIMARY)
                    .cursor(Cursor.POINTER)
                    .on(State.HOVER, h -> h.bg(Tokens.SURFACE_SUBTLE)))
        .select(CHECKMARK.selector(), s -> s.textColor(Tokens.ACCENT_TEXT))
        .select(ICON.selector(), s -> s.textColor(Tokens.TEXT_MUTED));
  }
}
