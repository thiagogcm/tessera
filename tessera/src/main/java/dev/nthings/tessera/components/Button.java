package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.span;

import dev.nthings.tessera.core.Command;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.ElementBlock;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.TagHost;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.Declarations;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.StyleBlock;
import dev.nthings.tessera.css.Styled;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Tone;
import dev.nthings.tessera.css.Transition;
import dev.nthings.tessera.css.Typography;
import dev.nthings.tessera.css.WhiteSpace;
import dev.nthings.tessera.foundation.FluentBuilder;
import dev.nthings.tessera.internal.css.Tints;
import org.jspecify.annotations.Nullable;

/// Native `<button>`, `type="button"` unless [#submit()] is called. [#of(String, Content...)]
/// creates a text button, accent and solid by default; [#icon(String, Content)] an icon-only one,
/// neutral and ghost by default. Use a link for navigation.
///
/// A button opens no id scope of its own, so the refs it binds and targets resolve in the enclosing
/// scope. Each setter returns the same button, for chaining.
public final class Button extends BuiltinComponent
    implements Styled<Button>, TagHost, FluentBuilder<Button> {

  private final TagElement button = Elements.button().attr("type", "button");
  private boolean styled = true;
  private boolean busy;
  private @Nullable Element iconContent;
  private @Nullable Declarations refinements;
  private Tone tone;
  private Variant variant;
  private Size size = Size.MD;
  private @Nullable ElementRef commandTarget;
  private @Nullable Command command;
  private @Nullable ElementBlock tooltip;

  private Button(Tone tone, Variant variant) {
    this.tone = tone;
    this.variant = variant;
  }

  /// Creates a button named `label`. Without `content`, `label` is its visible text. With
  /// `content`, the button shows the content and `label` becomes its `aria-label`, which assistive
  /// technology announces instead of the content text, so keep it matching the visible words.
  public static Button of(String label, Content... content) {
    var button = showing(content);
    if (content.length == 0) {
      button.button.text(label);
    } else {
      button.button.ariaLabel(label);
    }
    return button;
  }

  /// Creates a button named `label` that shows what `slot` renders for it, or the label itself.
  static Button of(String label, @Nullable Slot<String> slot) {
    return slot == null ? of(label) : of(label, slot.render(label));
  }

  /// Creates a button that shows `content` and takes its accessible name from the content's text.
  static Button showing(Content... content) {
    var button = new Button(Tone.ACCENT, Variant.SOLID);
    button.button.children(content);
    return button;
  }

  /// Creates a square button that shows only `icon`. The icon is decorative and hidden from
  /// assistive technology, so `label` is the button's only accessible name.
  public static Button icon(String label, Content icon) {
    var button = new Button(Tone.NEUTRAL, Variant.GHOST);
    button.button.ariaLabel(label);
    button.iconContent = icon.intoElement();
    return button;
  }

  @Override
  public Button self() {
    return this;
  }

  /// Keeps the button, its name, state, command and tooltip without default visual styles.
  public Button unstyled() {
    styled = false;
    return this;
  }

  /// Applies additional declarations to the control after its built-in styles, in call order.
  @Override
  public Button styles(StyleBlock block) {
    if (refinements == null) {
      refinements = new Declarations();
    }
    refinements.styles(block);
    return this;
  }

  /// Sets the semantic color. It does not change the surface or behavior.
  public Button tone(Tone tone) {
    this.tone = tone;
    return this;
  }

  /// Sets the surface.
  public Button variant(Variant variant) {
    this.variant = variant;
    return this;
  }

  /// Sets the control size. The default is `MD`.
  public Button size(Size size) {
    this.size = size;
    return this;
  }

  /// Makes the button `type="submit"`, so it submits its enclosing form. Buttons default to
  /// `type="button"`.
  public Button submit() {
    button.attr("type", "submit");
    return this;
  }

  /// Runs `command` on the element bound to `target`, replacing any earlier command. Dialog
  /// commands need a `<dialog>` target and popover commands need an element with a `popover`
  /// attribute, or the page fails with `incompatible-command-target`; custom commands accept any
  /// target. A target that is never bound fails with `unbound-reference`.
  public Button command(ElementRef target, Command command) {
    this.commandTarget = target;
    this.command = command;
    return this;
  }

  /// Runs `action` when the button is pressed in a browser root, as [TagElement#onClick(Runnable)]
  /// does.
  public Button onClick(Runnable action) {
    button.onClick(action);
    return this;
  }

  /// Binds `ref` to the `<button>` element, so other elements can reference it. The ref binds in
  /// the enclosing id scope, so `ElementRef.scoped("save")` inside an id scope with id `toolbar`
  /// emits `toolbar--save`. Binding several refs aliases them, as [TagElement#id(ElementRef)] does.
  public Button id(ElementRef ref) {
    button.id(ref);
    return this;
  }

  /// Sets the native `disabled` attribute, so the button cannot be activated or focused. Use
  /// `onlyIf(condition, Button::disabled)` to disable it conditionally.
  public Button disabled() {
    button.boolAttr("disabled");
    return this;
  }

  /// Sets `aria-busy="true"` and a progress cursor. The button stays enabled and clickable, so the
  /// application must guard the action itself.
  public Button busy() {
    busy = true;
    button.ariaBusy(true);
    return this;
  }

  /// Adds a hint popover shown while the button is hovered or focused; `tooltip` fills and styles
  /// the popover element, as [TagElement#tooltip(ElementBlock)] does.
  public Button tooltip(ElementBlock tooltip) {
    this.tooltip = tooltip;
    return this;
  }

  /// The `<button>` element this configuration renders, built now. Later setters do not change the
  /// returned element.
  @Override
  public TagElement toTagElement() {
    var element = button.toTagElement();
    if (iconContent != null) {
      element.child(
          span()
              .ariaHidden(true)
              .onlyIf(
                  styled,
                  box ->
                      box.inlineFlex()
                          .itemsCenter()
                          .justifyCenter()
                          .inlineSize(CssLength.em(1.25))
                          .blockSize(CssLength.em(1.25))
                          .flexShrink(0))
              .child(iconContent));
    }
    if (styled) {
      element
          .cursor(busy ? Cursor.PROGRESS : Cursor.POINTER)
          .inlineFlex()
          .itemsCenter()
          .justifyCenter()
          .gap(Tokens.SPACE_2)
          .typography(Typography.LABEL)
          .rounded(Tokens.RADIUS_MD)
          .textDecorationNone()
          .whiteSpace(WhiteSpace.NOWRAP)
          .styles(iconContent != null ? this::iconBox : this::paddedBox)
          .styles(s -> variant.paint(s, tone))
          .on(State.HOVER, this::hover)
          .on(State.FOCUS_VISIBLE, s -> s.focusRing(Tokens.ACCENT_PRIMARY))
          .on(State.DISABLED, s -> s.opacity(0.55).cursor(Cursor.NOT_ALLOWED))
          .on(Media.MOTION_SAFE, s -> s.transition(Transition.controlFeedback()));
    }
    element.ifPresent(refinements, (target, rules) -> target.styles(s -> s.mergeFrom(rules)));
    if (commandTarget != null && command != null) {
      element.command(commandTarget, command);
    }
    if (tooltip != null) {
      // Built for each placement, because the hint binds a ref of its own.
      element.tooltip(tooltip);
    }
    return element;
  }

  @Override
  Content expand(ViewContext context) {
    return toTagElement();
  }

  private void iconBox(Declarations style) {
    var box =
        switch (size) {
          case SM -> Tokens.SPACE_8;
          case MD -> Tokens.SPACE_10;
          case LG -> Tokens.SPACE_12;
        };
    style.inlineSize(box).blockSize(box);
  }

  private void paddedBox(Declarations style) {
    switch (size) {
      case SM -> style.fontSize(Tokens.FONT_SIZE_XS).px(Tokens.SPACE_3).py(Tokens.SPACE_1);
      case MD ->
          style
              .fontSize(Tokens.CONTROL_FONT_SIZE)
              .px(Tokens.CONTROL_PADDING_INLINE)
              .py(Tokens.SPACE_2);
      case LG -> style.fontSize(Tokens.FONT_SIZE_MD).px(Tokens.SPACE_5).py(Tokens.SPACE_3);
    }
  }

  private void hover(Declarations style) {
    switch (variant) {
      case SOLID, TINTED -> style.opacity(0.92);
      case OUTLINE, GHOST ->
          style.bg(tone == Tone.NEUTRAL ? Tokens.SURFACE_SUBTLE : Tints.BUTTON_HOVER.fill(tone));
    }
  }
}
