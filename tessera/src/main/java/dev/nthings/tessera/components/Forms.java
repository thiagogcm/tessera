package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.div;

import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.Role;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Animatable;
import dev.nthings.tessera.css.Appearance;
import dev.nthings.tessera.css.Background;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssImage;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.DesignToken;
import dev.nthings.tessera.css.ImageLayer;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.Resize;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Styled;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Tone;
import dev.nthings.tessera.css.Transition;
import dev.nthings.tessera.css.Typography;
import dev.nthings.tessera.internal.components.Tints;

/// Form control functions: styled inputs, a textarea and a switch, returned as plain elements you
/// can refine further. The controls are bare: wrap one with [Field#of(String, TagElement)] to add a
/// visible label, hint and error text. [#switchField(String, TagElement)] is a labelled switch row
/// and needs no wrapper; [Select] is the customizable select. Explicit validity from
/// [Field#validation(boolean, String)] takes precedence over browser validation styling.
public final class Forms {

  private Forms() {}

  /// Styled `<input>` of `type` submitted as `name`, such as `input("email", InputType.EMAIL)`.
  /// Wrap it with [Field#of(String, TagElement)] to label it.
  public static TagElement input(String name, InputType type) {
    return textControl(Elements.input(type).attr("name", name));
  }

  /// Styled `<textarea>` submitted as `name` with a minimum height of `minRows` lines plus 1rem. It
  /// grows with its content where the browser supports that. Wrap it with [Field#of(String,
  /// TagElement)] to label it.
  public static TagElement textarea(String name, int minRows) {
    return textControl(Elements.textarea().attr("name", name))
        .fieldSizingContent()
        .minBlockSize(CssLength.lh(minRows).plus(CssLength.rem(1)))
        .resize(Resize.VERTICAL);
  }

  /// On/off switch submitted as `name`: a checkbox with `role="switch"`, drawn as a track and a
  /// thumb.
  ///
  /// Chromium and Firefox have no native switch, so the checkbox is restyled and the thumb is a
  /// background layer that slides when checked. In forced colors, which would hide that drawing, it
  /// renders as the native checkbox. It starts off; add `initialChecked(true)` to start it on. Use
  /// [#switchField(String, TagElement)] to add a label.
  public static TagElement switchInput(String name) {
    return Elements.input(InputType.CHECKBOX)
        .attr("name", name)
        .role(Role.SWITCH)
        .appearance(Appearance.NONE)
        .inlineSize(CssLength.rem(2.5))
        .blockSize(CssLength.rem(1.5))
        .rounded(Tokens.RADIUS_FULL)
        .background(switchTrack(CssLength.zero(), Tokens.BORDER_SUBTLE))
        .cursor(Cursor.POINTER)
        .on(State.FOCUS_VISIBLE, s -> s.focusRing(Tokens.ACCENT_PRIMARY))
        .on(
            State.CHECKED,
            s -> s.background(switchTrack(CssLength.pct(100), Tokens.ACCENT_PRIMARY)))
        .on(
            Media.MOTION_SAFE,
            s -> s.transition(Transition.controlFeedback().properties(Animatable.BACKGROUND)))
        // Forced colors drop the drawn track and thumb, so fall back to the native checkbox.
        .on(
            Media.FORCED_COLORS,
            s ->
                s.appearance(Appearance.AUTO)
                    .inlineSize(CssLength.auto())
                    .blockSize(CssLength.auto()));
  }

  private static Background switchTrack(CssLength thumbX, DesignToken.Color trackColor) {
    var thumb =
        CssImage.radialGradient(
            new CssImage.Stop(CssColor.white(), CssLength.pct(80)),
            new CssImage.Stop(CssColor.transparent(), CssLength.pct(88)));
    return Background.over(
        trackColor,
        ImageLayer.of(thumb)
            .at(thumbX, CssLength.pct(50))
            .size(CssLength.rem(1.5), CssLength.rem(1.5)));
  }

  /// Labelled switch row: the visible `label` names `switchInput`, a [#switchInput(String)] such as
  /// `switchInput("digest").initialChecked(true)`.
  public static TagElement switchField(String label, TagElement switchInput) {
    return div()
        .flex()
        .itemsCenter()
        .justifyBetween()
        .gap(Tokens.SPACE_4)
        .py(Tokens.SPACE_1)
        .child(
            Elements.label()
                .labelFor(switchInput.ref())
                .typography(Typography.LABEL)
                .textColor(Tokens.CONTROL_FG)
                .cursor(Cursor.POINTER)
                .text(label))
        .child(switchInput);
  }

  private static TagElement textControl(TagElement control) {
    return controlChrome(control)
        .on(
            State.USER_INVALID,
            s ->
                // A tint of the field's own surface, so the text stays legible in dark mode.
                s.borderColor(Tokens.STATUS_DANGER).bg(Tints.INVALID_FIELD.fill(Tone.DANGER)))
        .on(State.USER_VALID, s -> s.borderColor(Tokens.STATUS_SUCCESS));
  }

  /// Shared padding, border, surface, type and focus styling for text-like form controls.
  static <S extends Styled<S>> S controlChrome(S control) {
    return control
        .px(Tokens.CONTROL_PADDING_INLINE)
        .py(Tokens.SPACE_2)
        .rounded(Tokens.RADIUS_LG)
        .border(Border.hairline(Tokens.BORDER_SUBTLE))
        .bg(Tokens.SURFACE_CARD)
        .textColor(Tokens.TEXT_PRIMARY)
        .fontSize(Tokens.FONT_SIZE_SM)
        .on(State.FOCUS_VISIBLE, s -> s.focusRing(Tokens.ACCENT_PRIMARY));
  }
}
