package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.footer;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.TextWrap;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Transform;
import java.util.ArrayList;
import java.util.List;

/// Centered modal `<dialog>` with a title, optional description, body, footer actions and a close
/// button. It opens and closes without author JavaScript: create one with [#of(String)], place it
/// on the page (directly or with `Documents.deferred`), and open it with its [#triggerButton] or a
/// button that targets its [#dialogRef()]. Escape or a click outside dismisses it.
///
/// The dialog, title and close button ids are prefixed with its [#scopeId(String)], as in
/// `<id>--dialog`. Without a scope id, the compiler numbers instances `modal-<n>`.
public final class Modal extends DialogView<Modal> {

  private final List<Element> actions = new ArrayList<>();

  private Modal(String title) {
    super(title);
  }

  /// Creates a modal whose heading, which also names the dialog, is `title`.
  public static Modal of(String title) {
    return new Modal(title);
  }

  /// Adds a muted paragraph to the body.
  public Modal bodyText(String text) {
    body.add(p().textColor(Tokens.TEXT_MUTED).textWrap(TextWrap.PRETTY).text(text));
    return this;
  }

  /// Adds buttons or links to the footer, before the close button.
  public Modal actions(IntoElement... actions) {
    for (var action : actions) {
      this.actions.add(action.intoElement());
    }
    return this;
  }

  @Override
  public Modal self() {
    return this;
  }

  @Override
  void configureScope(ScopeStyle scope) {
    scope.root(s ->
        s.styles(Overlays.PANEL)
            .maxInlineSize(CssLength.rem(32))
            .inlineSize(CssLength.pct(100).minus(CssLength.rem(2)))
            .p(Tokens.SPACE_6)
            .rounded(Tokens.RADIUS_XL));
    Overlays.dialog(scope, s -> s.opacity(0).transform(Transform.scale(0.95)));
  }

  @Override
  TagElement content(TagElement titles) {
    return div()
        .flex()
        .flexCol()
        .gap(Tokens.SPACE_5)
        .children(
            titles,
            div().flex().flexCol().gap(Tokens.SPACE_3).children(body),
            footer()
                .flex()
                .itemsCenter()
                .justifyEnd()
                .gap(Tokens.SPACE_3)
                .pt(Tokens.SPACE_2)
                .children(actions)
                .child(closeButton()));
  }
}
