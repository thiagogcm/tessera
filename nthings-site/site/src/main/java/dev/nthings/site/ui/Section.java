package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.*;

/// The heading of a wide part of a page, beside what it is about.
public record Section(IntoElement heading, IntoElement about) implements Scope {
  private static final Container FRAME = Container.named("section", Container.Type.INLINE_SIZE);

  @Override
  public String scopeName() {
    return "section";
  }

  @Override
  public void configureScope(ScopeStyle scope) {
    scope
        .root(s ->
            s.container(FRAME)
                .px(CssLength.fluid(rem(1), CssLength.dvw(4), rem(3)))
                .pt(CssLength.fluid(rem(3), CssLength.dvw(6), rem(5)))
                .pb(rem(2)))
        .select(
            ":scope > div", s -> s.maxInlineSize(Look.PAGE).mx(CssLength.auto()).grid().gap(rem(1)))
        .select(
            ":scope h2",
            s ->
                s.fontSize(CssLength.fluid(rem(1.75), CssLength.dvw(3), rem(2.375)))
                    // The text beside it starts higher.
                    .scrollMarginBlockStart(rem(5)))
        .select(
            ":scope p",
            s -> s.textColor(Tokens.TEXT_MUTED).textWrap(TextWrap.PRETTY).maxInlineSize(rem(42)))
        .on(
            FRAME.atLeast(rem(58)),
            wide ->
                wide.select(
                    ":scope > div",
                    s -> s.gridColumns(TrackList.equal(2)).colGap(rem(4)).itemsEnd()));
  }

  @Override
  public TagElement expand(ViewContext context) {
    return div(div(heading, p(about)));
  }
}
