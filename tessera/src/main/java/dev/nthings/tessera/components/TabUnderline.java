package dev.nthings.tessera.components;

import dev.nthings.tessera.css.Anchor;
import dev.nthings.tessera.css.Animatable;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssContent;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Transition;

/// Underline shared by [NavTabs] and [ContentTabs], sliding to the active tab.
final class TabUnderline {

  private TabUnderline() {}

  /// Anchor-positioned underline sliding to the tab carrying `anchorIdent`.
  static ScopeStyle apply(ScopeStyle scope, String barSelector, Anchor anchorIdent) {
    return scope.select(
        barSelector,
        s ->
            s.content(CssContent.empty())
                .absolute()
                .positionAnchor(anchorIdent)
                .insetBlockStart(
                    CssLength.anchor(CssLength.AnchorSide.BOTTOM).minus(CssLength.px(2)))
                .insetInlineStart(CssLength.anchor(CssLength.AnchorSide.INSIDE))
                .insetInlineEnd(CssLength.anchor(CssLength.AnchorSide.INSIDE))
                // A border rather than a background, so forced colors keep the line.
                .blockSize(CssLength.px(0))
                .borderBlockStart(Border.solid(CssLength.px(2), Tokens.ACCENT_PRIMARY))
                .transition(
                    Transition.controlFeedback().properties(Animatable.INSET).whenMotionSafe()));
  }
}
