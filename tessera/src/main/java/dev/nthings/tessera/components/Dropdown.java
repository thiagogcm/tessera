package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.button;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.hr;
import static dev.nthings.tessera.core.Elements.span;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.core.BuiltinCommand;
import dev.nthings.tessera.core.Command;
import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.PopoverMode;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Cursor;
import dev.nthings.tessera.css.PositionArea;
import dev.nthings.tessera.css.PositionTry;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.TextAlign;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Tone;
import dev.nthings.tessera.css.Translation;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.authoring.BundledBehavior;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/// Menu of links, command buttons, and custom items, opened from a trigger button. The panel opens
/// below the trigger, flips to another side when it does not fit, and closes on Escape or on an
/// outside click. Create one with [#of(String)] and add [Item]s:
///
/// ```java
/// Dropdown.of("Go to")
///     .item(Dropdown.Item.link("/forms", "Forms").withShortcut("G F"))
///     .separator()
///     .item(Dropdown.Item.command("open", inspector, BuiltinCommand.SHOW_MODAL, "Inspect"));
/// ```
///
/// When an item opens a modal dialog, closing the dialog returns focus to the menu's trigger: a
/// static document emits a menu with command or custom items as a `tessera-menu` element and loads
/// its script once.
///
/// The trigger, panel and command item ids are prefixed with its [#scopeId(String)]. Without a
/// scope id, the compiler numbers instances `dropdown-<n>`.
public final class Dropdown extends CustomizableScope<Dropdown> {

  /// Trigger of this Dropdown.
  public static final ComponentPart<Dropdown> TRIGGER = new ComponentPart<>(":scope > button");

  /// Trigger of this Dropdown while its panel is open.
  public static final ComponentPart<Dropdown> OPEN_TRIGGER =
      new ComponentPart<>(":scope > button:has(+ [popover]:popover-open)");

  /// Panel of this Dropdown.
  public static final ComponentPart<Dropdown> PANEL = new ComponentPart<>(":scope > [popover]");

  /// Open panel of this Dropdown.
  public static final ComponentPart<Dropdown> OPEN_PANEL =
      new ComponentPart<>(":scope > [popover]:popover-open");

  /// Item of this Dropdown.
  public static final ComponentPart<Dropdown> ITEM = new ComponentPart<>(":scope .dropdown-item");

  /// Hint of this Dropdown.
  public static final ComponentPart<Dropdown> HINT = new ComponentPart<>(":scope .dropdown-hint");

  /// Information for the visible label of an item. Shortcut hints are rendered separately.
  public record Entry(String label, boolean command) {}

  private @Nullable Slot<String> triggerSlot;
  private @Nullable Slot<Entry> itemSlot;

  /// Replaces the trigger contents, including the arrow. The label still names the trigger.
  public Dropdown triggerContent(Slot<String> slot) {
    triggerSlot = slot;
    return this;
  }

  /// Replaces the label of built-in menu items, keeping their original accessible names.
  public Dropdown itemContent(Slot<Entry> slot) {
    itemSlot = slot;
    return this;
  }

  /// One link or command entry of a [Dropdown], added with [Dropdown#item(Item)]. The value is
  /// immutable: [#withShortcut(String)] returns a new one.
  @CheckReturnValue
  public static final class Item {
    private final Supplier<TagElement> control;
    private final String label;
    private final @Nullable String shortcut;
    private final boolean command;

    private Item(
        Supplier<TagElement> control, String label, @Nullable String shortcut, boolean command) {
      this.control = control;
      this.label = label;
      this.shortcut = shortcut;
      this.command = command;
    }

    /// A link to `href` showing `label`.
    public static Item link(String href, String label) {
      return new Item(() -> a(href).attr("class", ITEM_CLASS), label, null, false);
    }

    /// A button showing `label` that runs `command` on `target`, under the rules of
    /// [Button#command]. `buttonId` is its DOM id within the menu; reusing an id fails with
    /// `duplicate-id`.
    public static Item command(String buttonId, ElementRef target, Command command, String label) {
      return new Item(
          () ->
              button()
                  .id(ElementRef.scoped(buttonId))
                  .attr("class", ITEM_CLASS)
                  .command(target, command),
          label,
          null,
          true);
    }

    /// The same item with `hint`, such as `G F`, shown at its end. The hint is visual only and is
    /// hidden from assistive technology.
    public Item withShortcut(String hint) {
      return new Item(control, label, hint, command);
    }

    TagElement toElement(@Nullable Slot<Entry> slot) {
      var element = control.get();
      if (slot == null) {
        element.child(span().text(label));
      } else {
        element.ariaLabel(label).child(slot.render(new Entry(label, command)));
      }
      if (shortcut != null) {
        element.child(span().attr("class", "dropdown-hint").ariaHidden(true).text(shortcut));
      }
      return element;
    }
  }

  private static final String ITEM_CLASS = "dropdown-item";

  private static final PositionArea DEFAULT_AREA =
      PositionArea.of(PositionArea.Part.BLOCK_END, PositionArea.Part.SPAN_INLINE_END);

  private final String label;
  private final List<Supplier<Element>> items = new ArrayList<>();

  /// Whether an item may open a dialog: a command item, or a custom one, which can hold any button.
  private boolean opensDialogs;

  private ElementRef panel = ElementRef.scoped("panel");
  private PositionArea area = DEFAULT_AREA;

  private Dropdown(String label) {
    this.label = label;
  }

  /// Creates an empty menu whose trigger button shows `label`, which also names it.
  public static Dropdown of(String label) {
    return new Dropdown(label);
  }

  /// Places the panel in `area` around its trigger button. Defaults to `block-end span-inline-end`.
  public Dropdown positionArea(PositionArea area) {
    this.area = area;
    return this;
  }

  /// Adds a link or command item built with [Item#link] or [Item#command].
  public Dropdown item(Item item) {
    items.add(() -> item.toElement(itemSlot));
    opensDialogs |= item.command;
    return this;
  }

  /// Adds a custom item. Give it the `dropdown-item` class to get the menu item styling.
  public Dropdown item(IntoElement customItem) {
    var element = customItem.intoElement();
    items.add(() -> element);
    opensDialogs = true;
    return this;
  }

  /// Adds a horizontal rule between items.
  public Dropdown separator() {
    items.add(() ->
        hr().onlyIf(
                styled(),
                line ->
                    line.border(Border.none())
                        .borderBlockStart(Border.hairline(Tokens.BORDER_SUBTLE))
                        .my(Tokens.SPACE_1)));
    return this;
  }

  @Override
  public Dropdown self() {
    return this;
  }

  @Override
  void configureBehavior(ComponentStyle<Dropdown> scope) {
    scope.part(
        PANEL,
        s ->
            s.positionArea(area)
                .inset(CssLength.auto())
                .positionTryFallbacks(
                    PositionTry.flip(PositionTry.Flip.BLOCK),
                    PositionTry.flip(PositionTry.Flip.INLINE),
                    PositionTry.flip(PositionTry.Flip.BLOCK, PositionTry.Flip.INLINE)));
  }

  @Override
  void configureTheme(ComponentStyle<Dropdown> scope) {
    scope
        .root(s -> s.inlineFlex())
        .select(
            ":scope > [popover]",
            s ->
                s.styles(Overlays.PANEL)
                    .mt(Tokens.SPACE_1_5)
                    .minInlineSize(CssLength.rem(14))
                    .p(Tokens.SPACE_1_5)
                    .rounded(Tokens.RADIUS_XL))
        .select(":scope > [popover]:popover-open", s -> s.flex().flexCol().gap(Tokens.SPACE_0_5))
        .select(
            ":scope .dropdown-item",
            s ->
                s.flex()
                    .itemsCenter()
                    .justifyBetween()
                    .gap(Tokens.SPACE_4)
                    .inlineSize(CssLength.pct(100))
                    .px(Tokens.SPACE_3)
                    .py(Tokens.SPACE_2)
                    .rounded(Tokens.RADIUS_MD)
                    .bg(CssColor.transparent())
                    .textColor(Tokens.TEXT_PRIMARY)
                    .fontSize(Tokens.FONT_SIZE_SM)
                    .border(Border.none())
                    .textAlign(TextAlign.START)
                    .cursor(Cursor.POINTER)
                    .textDecorationNone()
                    .on(State.HOVER, h -> h.bg(Tokens.SURFACE_SUBTLE)))
        .select(
            ":scope .dropdown-hint",
            s -> s.textColor(Tokens.TEXT_MUTED).fontSize(Tokens.FONT_SIZE_XS).ms(CssLength.auto()));
    Overlays.motion(
        scope,
        ":scope > [popover]",
        ":popover-open",
        "",
        s -> s.opacity(0).translate(Translation.y(CssLength.rem(-0.25))));
  }

  /// Returns the ref bound to the popover panel, for use as a command target outside the menu.
  public ElementRef panelRef() {
    return panel;
  }

  /// Binds the panel to `panel` instead of a generated ref. Refs compare by identity, so pass the
  /// same ref in every render that targets the panel.
  public Dropdown bindPanel(ElementRef panel) {
    this.panel = panel;
    return this;
  }

  @Override
  TagElement expand(ViewContext context) {
    var root = div();
    if (opensDialogs) {
      // The bundled behavior emits the host as `<tessera-menu>`.
      AuthoringAccess.get().tag(root).behavior = BundledBehavior.MENU;
    }
    var trigger =
        (triggerSlot == null ? Button.of(label) : Button.of(label, triggerSlot.render(label)))
            .onlyIf(!styled(), Button::unstyled)
            .tone(Tone.NEUTRAL)
            .variant(Variant.OUTLINE)
            .id(ElementRef.scoped("trigger"))
            .command(panel, BuiltinCommand.TOGGLE_POPOVER)
            .toTagElement();
    if (styled() && triggerSlot == null) {
      trigger.child(span().ariaHidden(true).textColor(Tokens.TEXT_MUTED).text("▾"));
    }
    var menu = div().id(panel).popover(PopoverMode.AUTO);
    items.forEach(item -> menu.child(item.get()));
    return root.children(trigger, menu);
  }
}
