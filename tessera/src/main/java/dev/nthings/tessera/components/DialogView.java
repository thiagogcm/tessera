package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.h2;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.core.BuiltinCommand;
import dev.nthings.tessera.core.ClosedBy;
import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.TextWrap;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Tone;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// Options shared by [Modal] and [Drawer]: a titled modal `<dialog>` with an optional description,
/// a body and a close button. Each setter returns the same dialog, for chaining.
///
/// @param <D> the concrete dialog type
abstract class DialogView<D extends DialogView<D>> extends CustomizableScope<D> {

  private @Nullable Slot<String> titleSlot;
  private @Nullable Slot<String> closeSlot;

  /// Replaces the contents of the heading. The original title names the heading and dialog.
  public D titleContent(Slot<String> slot) {
    titleSlot = slot;
    return self();
  }

  /// Replaces the contents of the close button. The final close label names the button.
  public D closeContent(Slot<String> slot) {
    closeSlot = slot;
    return self();
  }

  private final String title;
  private ElementRef dialog = ElementRef.scoped("dialog");
  private boolean opened;
  private @Nullable String description;
  private final List<Element> body = new ArrayList<>();
  private String closeLabel = "Close";

  DialogView(String title) {
    this.title = title;
  }

  /// Sets muted text under the title.
  public D description(String description) {
    this.description = description;
    return self();
  }

  /// Adds content to the body, in order.
  public D body(IntoElement... content) {
    for (var child : content) {
      body.add(child.intoElement());
    }
    return self();
  }

  /// Renders the dialog with `open` on load, so it is visible and non-modal.
  public D opened() {
    opened = true;
    return self();
  }

  /// Sets the close button's text. The default is `Close`.
  public D closeLabel(String label) {
    this.closeLabel = label;
    return self();
  }

  /// Creates a neutral, outlined button that opens this dialog with `command="show-modal"`.
  public Button triggerButton(String label) {
    return Button.of(label)
        .onlyIf(!styled(), Button::unstyled)
        .tone(Tone.NEUTRAL)
        .variant(Variant.OUTLINE)
        .command(dialog, BuiltinCommand.SHOW_MODAL);
  }

  /// Returns the ref bound to the `<dialog>`, for invokers placed elsewhere. The dialog must still
  /// be placed on the page, directly or through `Documents.deferred`, or the invoker reports
  /// `unbound-reference`.
  public ElementRef dialogRef() {
    return dialog;
  }

  /// Binds the `<dialog>` to `dialog` instead of a generated ref, so a callback that outlives the
  /// render can still target it. Reuse the same ref on every render.
  public D bindDialog(ElementRef dialog) {
    this.dialog = dialog;
    return self();
  }

  /// Styles the heading block that `titles` selects: the title over the muted description.
  static void titles(ScopeStyle scope, String titles) {
    scope
        .select(titles, s -> s.flex().flexCol().gap(Tokens.SPACE_1))
        .select(titles + " > h2", s -> s.fontSize(Tokens.FONT_SIZE_LG).textWrap(TextWrap.BALANCE))
        .select(titles + " > p", s -> s.textColor(Tokens.TEXT_MUTED).fontSize(Tokens.FONT_SIZE_SM));
  }

  @Override
  void configureBehavior(ComponentStyle<D> scope) {
    Overlays.hideClosed(scope);
  }

  @Override
  final TagElement expand(ViewContext context) {
    var heading = ElementRef.scoped("title");
    var name = h2().id(heading);
    if (titleSlot == null) {
      name.text(title);
    } else {
      name.ariaLabel(title).child(titleSlot.render(title));
    }
    var titles = div().attr("class", "dialog-titles").child(name);
    if (description != null) {
      titles.child(p().text(description));
    }
    return Elements.dialog()
        .id(dialog)
        .ariaLabelledBy(heading)
        .closedBy(ClosedBy.ANY)
        .onlyIf(opened, el -> el.boolAttr("open"))
        .child(content(titles, div().attr("class", "dialog-body").children(body)));
  }

  /// Lays out the dialog from `titles`, its heading and description, and its body.
  abstract TagElement content(TagElement titles, TagElement body);

  /// The button that closes the dialog; its id is `<instance id>--close`.
  Button closeButton() {
    return (closeSlot == null
            ? Button.of(closeLabel)
            : Button.of(closeLabel, closeSlot.render(closeLabel)))
        .onlyIf(!styled(), Button::unstyled)
        .id(ElementRef.scoped("close"))
        .command(dialog, BuiltinCommand.CLOSE);
  }
}
