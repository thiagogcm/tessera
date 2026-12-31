package dev.nthings.tessera.rebuild.redux;

import module java.base;
import module dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

final class Links {
  private Links() {}

  static TagElement local(String href, String text) {
    return a(href, text).textColor(Tokens.TEXT_PRIMARY).textDecorationNone();
  }

  static TagElement accent(String href, String text) {
    return a(href, text).textColor(Tokens.ACCENT_TEXT);
  }

  static TagElement external(String href, String text) {
    return a(href)
        .attr("target", "_blank")
        .attr("rel", "noopener noreferrer")
        .textColor(Tokens.TEXT_PRIMARY)
        .textDecorationNone()
        .children(span(text), FeatureIcons.external());
  }

  static TagElement nav(PageAddress here, String href, String text) {
    var link =
        a(href, text)
            .textColor(Tokens.TEXT_PRIMARY)
            .transition(Transition.controlFeedback())
            .on(State.FOCUS_VISIBLE, focus -> focus.focusRing(Tokens.ACCENT_PRIMARY))
            .on(State.anyOf(State.HOVER, State.FOCUS_VISIBLE, State.CURRENT),
                s -> s.textColor(Tokens.ACCENT_TEXT))
            .textDecorationNone()
            .fontSize(rem(1))
            .px(rem(0.6))
            .py(rem(0.4));
    if (here.isCurrent(href)) {
      link.ariaCurrent(AriaCurrent.PAGE);
    }
    return link;
  }
}
