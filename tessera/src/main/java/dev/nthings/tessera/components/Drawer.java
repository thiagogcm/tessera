package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.header;

import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.StyleBlock;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Tone;
import dev.nthings.tessera.css.Translation;

/// Modal `<dialog>` sheet that slides in from an edge, with a title, optional description, body and
/// a close button in its header. Create one with [#of(String)]; it docks to the inline-end edge
/// unless [#side(Side)] changes it. Place it and open it as a [Modal].
///
/// The dialog, title and close button ids are prefixed with its [#scopeId(String)]. Without a scope
/// id, the compiler numbers instances `drawer-<n>`.
public final class Drawer extends DialogView<Drawer> {

  /// Edge a drawer docks to and slides in from. `INLINE_START` is the left edge in left-to-right
  /// text and the right edge in right-to-left text.
  public enum Side {
    INLINE_START,
    INLINE_END
  }

  private Side side = Side.INLINE_END;

  private Drawer(String title) {
    super(title);
  }

  /// Creates a drawer on the inline-end edge whose heading, which also names the dialog, is
  /// `title`.
  public static Drawer of(String title) {
    return new Drawer(title);
  }

  /// Sets the edge the drawer docks to. The default is `INLINE_END`.
  public Drawer side(Side side) {
    this.side = side;
    return this;
  }

  @Override
  public Drawer self() {
    return this;
  }

  @Override
  void configureScope(ScopeStyle scope) {
    var start = side == Side.INLINE_START;
    scope.root(s ->
        s.styles(Overlays.PANEL)
            .my(CssLength.px(0))
            .ms(start ? CssLength.px(0) : CssLength.auto())
            .me(start ? CssLength.auto() : CssLength.px(0))
            .blockSize(CssLength.dvh(100))
            .maxBlockSize(CssLength.dvh(100))
            .inlineSize(CssLength.min(CssLength.rem(24), CssLength.dvw(85)))
            .p(Tokens.SPACE_6));
    // The start edge is the left one in left-to-right text and the right one in right-to-left.
    Overlays.dialog(scope, offscreen(start ? -100 : 100));
    Overlays.motion(scope, ":scope:dir(rtl)", ":open", "", offscreen(start ? 100 : -100));
  }

  /// Shifted out of view by `percent` of the drawer's width.
  private static StyleBlock offscreen(double percent) {
    return s -> s.opacity(0).translate(Translation.of(CssLength.pct(percent), CssLength.zero()));
  }

  @Override
  TagElement content(TagElement titles) {
    return div()
        .flex()
        .flexCol()
        .blockSize(CssLength.pct(100))
        .children(
            header()
                .flex()
                .itemsCenter()
                .justifyBetween()
                .gap(Tokens.SPACE_4)
                .py(Tokens.SPACE_2)
                .borderBlockEnd(Border.hairline(Tokens.BORDER_SUBTLE))
                .children(
                    titles,
                    closeButton().tone(Tone.NEUTRAL).variant(Variant.OUTLINE).size(Size.SM)),
            div().flex().flexCol().gap(Tokens.SPACE_4).py(Tokens.SPACE_4).children(body));
  }
}
