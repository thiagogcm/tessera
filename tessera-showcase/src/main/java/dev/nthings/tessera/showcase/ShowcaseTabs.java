package dev.nthings.tessera.showcase;

import dev.nthings.tessera.components.ComponentStyle;
import dev.nthings.tessera.components.ContentTabs;
import dev.nthings.tessera.components.Size;
import dev.nthings.tessera.components.StyleRecipe;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Media;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Tokens;

/// Two presentations of the same keyboard-operated tab list.
final class ShowcaseTabs {
  enum Look {
    LINE,
    PILL
  }

  static final StyleRecipe<ComponentStyle.Block<ContentTabs>, Look, Size> RECIPE =
      StyleRecipe.component(
              ContentTabs.class,
              Look.LINE,
              Size.MD,
              scope ->
                  scope.part(
                      ContentTabs.TAB,
                      tab ->
                          tab.on(
                              State.anyOf(State.HOVER, State.FOCUS_VISIBLE),
                              s -> s.textColor(Tokens.ACCENT_TEXT))))
          .variant(
              Look.LINE, scope -> scope.part(ContentTabs.SELECTED_TAB, tab -> tab.fontWeight(700)))
          .variant(
              Look.PILL,
              scope ->
                  scope
                      .part(ContentTabs.TAB_LIST, s -> s.p(Tokens.SPACE_2))
                      .part(
                          ContentTabs.TAB,
                          s ->
                              s.rounded(Tokens.RADIUS_FULL)
                                  .border(Border.solid(CssLength.px(1), CssColor.transparent())))
                      .part(
                          ContentTabs.SELECTED_TAB,
                          s ->
                              s.bg(Tokens.SURFACE_CARD)
                                  .borderColor(Tokens.ACCENT_TEXT)
                                  .textColor(Tokens.ACCENT_TEXT)
                                  .on(Media.FORCED_COLORS, f -> f.underline()))
                      .part(ContentTabs.UNDERLINE, s -> s.hidden()))
          .size(
              Size.SM,
              scope ->
                  scope.part(ContentTabs.TAB, tab -> tab.px(Tokens.SPACE_3).py(Tokens.SPACE_2)));

  private ShowcaseTabs() {}
}
