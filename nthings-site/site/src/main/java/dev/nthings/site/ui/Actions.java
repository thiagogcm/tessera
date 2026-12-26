package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.*;
import java.util.List;

/// The next steps from a page, as pads to press.
public record Actions(List<TagElement> links) implements Scope {
  @Override
  public String scopeName() {
    return "actions";
  }

  @Override
  public void configureScope(ScopeStyle scope) {
    scope
        .root(s -> s.flex().flexWrap().gap(rem(0.75)).mt(rem(1.5)))
        .select(
            ":scope a",
            s ->
                s.typography(Look.LABEL)
                    .fontSize(rem(1))
                    .fontWeight(660)
                    .px(rem(1.125))
                    .py(rem(0.625))
                    .textColor(Tokens.TEXT_PRIMARY)
                    .textDecorationNone()
                    .border(Border.solid(px(2), Look.PACKAGE_EDGE))
                    .on(State.HOVER, h -> h.borderColor(Look.TRACE)))
        .select(
            ":scope a.first",
            s ->
                s.bg(Look.RULE)
                    .textColor(Tokens.SURFACE_CANVAS)
                    .borderColor(Look.RULE)
                    .on(State.HOVER, h -> h.bg(Look.TRACE)));
  }

  @Override
  public TagElement expand(ViewContext context) {
    return div().boolAttr("data-search-ignore").children(links);
  }
}
