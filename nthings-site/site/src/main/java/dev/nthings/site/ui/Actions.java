package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.components.Size;
import dev.nthings.tessera.components.StyleRecipe;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.*;
import java.util.List;

/// The next steps from a page, as pads to press.
public record Actions(List<TagElement> links) implements Scope {
  enum Finish {
    OUTLINE,
    PRIMARY,
    SIGNAL,
    BOARD
  }

  static final StyleRecipe<StyleBlock, Finish, Size> PADS =
      StyleRecipe.element(
              Finish.OUTLINE,
              Size.MD,
              s -> s.typography(Look.LABEL).textColor(Tokens.TEXT_PRIMARY).textDecorationNone())
          .size(Size.MD, s -> s.fontSize(rem(1)).fontWeight(660).px(rem(1.125)).py(rem(0.625)))
          .size(Size.SM, s -> s.px(rem(0.625)).py(rem(0.4375)))
          .variant(
              Finish.OUTLINE,
              s ->
                  s.border(Border.solid(px(2), Look.PACKAGE_EDGE))
                      .on(
                          State.anyOf(State.HOVER, State.FOCUS_VISIBLE),
                          h -> h.borderColor(Look.TRACE)))
          .variant(
              Finish.PRIMARY,
              s ->
                  s.bg(Look.RULE)
                      .textColor(Tokens.SURFACE_CANVAS)
                      .border(Border.solid(px(2), Look.RULE))
                      .on(
                          State.anyOf(State.HOVER, State.FOCUS_VISIBLE),
                          h -> h.bg(Look.TRACE).borderColor(Look.TRACE)))
          .variant(
              Finish.BOARD,
              s ->
                  s.border(Border.solid(px(2), Look.SIGNAL_LINE))
                      .on(
                          State.anyOf(State.HOVER, State.FOCUS_VISIBLE),
                          h -> h.bg(Look.SIGNAL).textColor(Look.SIGNAL_INK)))
          .variant(
              Finish.SIGNAL,
              s ->
                  s.bg(Look.SIGNAL)
                      .textColor(Look.SIGNAL_INK)
                      .border(Border.none())
                      .cursor(Cursor.POINTER))
          .combination(Finish.SIGNAL, Size.MD, s -> s.fontWeight(680));

  @Override
  public String scopeName() {
    return "actions";
  }

  @Override
  public void configureScope(ScopeStyle scope) {
    scope
        .root(s -> s.flex().flexWrap().gap(rem(0.75)).mt(rem(1.5)))
        .select(":scope a:not(.first)", PADS.defaults())
        .select(":scope a.first", PADS.forVariant(Finish.PRIMARY));
  }

  @Override
  public TagElement expand(ViewContext context) {
    return div().boolAttr("data-search-ignore").children(links);
  }
}
