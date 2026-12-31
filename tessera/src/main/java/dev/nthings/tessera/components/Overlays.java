package dev.nthings.tessera.components;

import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssFilter;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.Shadow;
import dev.nthings.tessera.css.StyleBlock;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Transform;
import dev.nthings.tessera.css.Transition;

/// The look and motion shared by the panels that open over the page: dialogs, drawers, the search
/// palette, menus and select lists.
final class Overlays {

  /// A card surface raised over the page.
  static final StyleBlock PANEL =
      s ->
          s.bg(Tokens.SURFACE_CARD)
              .textColor(Tokens.TEXT_PRIMARY)
              .border(Border.hairline(Tokens.BORDER_SUBTLE))
              .shadow(
                  Shadow.drop(
                      CssLength.px(24),
                      CssLength.px(48),
                      CssLength.px(-12),
                      CssColor.oklch(0, 0, 0, 0.28)));

  private Overlays() {}

  /// Keeps the scope's own `<dialog>` hidden while closed, whatever display its root sets.
  static <C> void hideClosed(ComponentStyle<C> scope) {
    scope.select(":scope:not([open])", s -> s.hidden());
  }

  /// The theme of a dialog in the middle of the page, at most `maxInlineSize` wide, that grows into
  /// view.
  static void centered(ComponentStyle<?> scope, CssLength maxInlineSize) {
    scope.root(s ->
        s.styles(PANEL)
            .maxInlineSize(maxInlineSize)
            .inlineSize(CssLength.pct(100).minus(CssLength.rem(2)))
            .rounded(Tokens.RADIUS_XL));
    dialog(scope, s -> s.opacity(0).transform(Transform.scale(0.95)));
  }

  /// Dims and blurs the page behind the scope's own `<dialog>`, and animates the dialog in from
  /// `closed` and back while the backdrop fades.
  static <C> void dialog(ComponentStyle<C> scope, StyleBlock closed) {
    scope.select(
        ":scope::backdrop",
        s -> s.bg(CssColor.oklch(0, 0, 0, 0.45)).backdropFilter(CssFilter.blur(CssLength.px(4))));
    motion(scope, ":scope", ":open", "", closed);
    motion(scope, ":scope", ":open", "::backdrop", s -> s.opacity(0));
  }

  /// Animates `element` in from `closed` when `state` begins to hold and back when it ends;
  /// `closed` styles its `pseudo`-element when that is not empty. Reduced motion drops both.
  static <C> void motion(
      ComponentStyle<C> scope, String element, String state, String pseudo, StyleBlock closed) {
    scope.on(
        Media.MOTION_SAFE,
        motion ->
            motion
                .select(element + pseudo, s -> s.transition(Transition.overlayEntry()))
                .select(element + ":not(" + state + ")" + pseudo, closed)
                .select(element + state + pseudo, s -> s.startingStyle(closed)));
  }
}
