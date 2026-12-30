package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.span;

import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Typography;
import dev.nthings.tessera.internal.components.WidgetBridge.FieldParts;
import org.jspecify.annotations.Nullable;

/// Labelled container for a form control: a visible `<label>` that names the control, optional hint
/// text that describes it, and error text shown while it is `:user-invalid`. Create one with
/// [#of(String, TagElement)] for a control from [Forms] or [#of(String, Select)].
///
/// The control, hint and error ids are prefixed with its [#scopeId(String)]. Without a scope id,
/// the compiler numbers instances `field-<n>`.
public final class Field extends BuiltinScope<Field> {

  /// The visible label.
  public static final ComponentPart<Field> LABEL = new ComponentPart<>(":scope .field-label");

  /// The optional control description.
  public static final ComponentPart<Field> HINT = new ComponentPart<>(":scope .field-hint");

  /// The validation message container.
  public static final ComponentPart<Field> ERROR = new ComponentPart<>(":scope .field-error");

  private final String label;

  /// The control to render: the bare control from [#of(String, TagElement)], or the `<select>` from
  /// [#of(String, Select)].
  private final TagElement control;

  private final @Nullable Select select;
  private @Nullable String hint;
  private @Nullable String error;

  /// Explicit validity, or `null` while the browser decides.
  private @Nullable Boolean invalid;

  private Field(String label, TagElement control, @Nullable Select select) {
    super(Field::styles);
    this.label = label;
    this.control = control;
    this.select = select;
  }

  /// Wraps `control`, such as [Forms#input], in a field labelled `label`. The control gets an
  /// assigned id unless you bind one with `control.id(ref)`.
  public static Field of(String label, TagElement control) {
    return new Field(label, control, null);
  }

  /// Wraps `select` in a field labelled `label`.
  public static Field of(String label, Select select) {
    return new Field(label, select.control(), select);
  }

  /// Sets hint text shown above the control and linked to it with `aria-describedby`.
  public Field hint(String hint) {
    this.hint = hint;
    return this;
  }

  /// Sets error text shown while the control is `:user-invalid`. The control references the text
  /// through `aria-errormessage`.
  public Field error(String error) {
    this.error = error;
    return this;
  }

  /// Sets explicit validity, overriding the browser's: `message` replaces the [#error(String)] text
  /// and shows while `invalid` is true.
  public Field validation(boolean invalid, @Nullable String message) {
    this.invalid = invalid;
    this.error = message;
    return this;
  }

  @Override
  public Field self() {
    return this;
  }

  @Override
  TagElement expand(ViewContext context) {
    var parts = parts();
    var scope = parts.controlScope();
    return parts
        .host()
        .child(scope != null ? scope : parts.control())
        .ifPresent(parts.error(), TagElement::child);
  }

  FieldParts parts() {
    var control = this.control.toTagElement();
    var host =
        div()
            .child(
                Elements.label().labelFor(control.ref()).attr("class", "field-label").text(label));
    if (hint != null) {
      var ref = ElementRef.scoped("hint");
      host.child(span().id(ref).attr("class", "field-hint").text(hint));
      control.ariaDescribedBy(ref);
    }
    if (invalid != null) {
      control.ariaInvalid(invalid);
    }
    TagElement message = null;
    if (error != null && !Boolean.FALSE.equals(invalid)) {
      var ref = ElementRef.scoped("error");
      control.ariaErrorMessage(ref);
      message =
          div()
              .id(ref)
              .attr("class", "field-error")
              .child(span().ariaHidden(true).text("⚠ "))
              .child(span().text(error));
    }
    return new FieldParts(
        host, control, select == null ? null : select.scoped(_ -> control), message);
  }

  private static void styles(ScopeStyle scope) {
    // Match this field’s own control. Descendant matches can bleed across repeated scopes.
    var invalid = ":scope:has(> " + State.selector(State.USER_INVALID) + ") ";
    var valid = ":scope:has(> " + State.selector(State.USER_VALID) + ") ";
    scope
        .root(s -> s.flex().flexCol().gap(Tokens.SPACE_1))
        .select(LABEL.selector(), s -> s.typography(Typography.LABEL).textColor(Tokens.CONTROL_FG))
        .select(HINT.selector(), s -> s.fontSize(Tokens.FONT_SIZE_XS).textColor(Tokens.TEXT_MUTED))
        .select(
            ERROR.selector(),
            s ->
                s.hidden()
                    .fontSize(Tokens.FONT_SIZE_XS)
                    .fontWeight(500)
                    .textColor(Tokens.STATUS_DANGER_TEXT)
                    .itemsCenter()
                    .gap(Tokens.SPACE_1))
        .select(invalid + ".field-error", s -> s.flex())
        .select(invalid + ".field-label", s -> s.textColor(Tokens.STATUS_DANGER_TEXT))
        .select(valid + ".field-label", s -> s.textColor(Tokens.STATUS_SUCCESS_TEXT));
  }
}
