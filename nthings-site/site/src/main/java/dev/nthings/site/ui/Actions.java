package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import module dev.nthings.tessera.compiler;
import module java.base;

import dev.nthings.site.design.Look;

/// The next steps from a project.
public record Actions(List<TagElement> links) implements Scope {
  static final StyleBlock PRIMARY =
      s ->
          s.styles(Look.button())
              .styles(Look.lit())
              .fontSize(rem(1))
              .fontWeight(620)
              .px(rem(1.125))
              .py(rem(0.625))
              .on(
                  State.HOVER,
                  h -> h.bg(Look.TRACE).borderColor(Look.TRACE).textColor(Look.SIGNAL_INK));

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
                s.styles(Look.button())
                    .textDecorationNone()
                    .fontSize(rem(1))
                    .px(rem(1.125))
                    .py(rem(0.625)))
        .select(":scope a.first", PRIMARY);
  }

  @Override
  public TagElement expand(ViewContext context) {
    return div().boolAttr("data-search-ignore").children(links);
  }
}
