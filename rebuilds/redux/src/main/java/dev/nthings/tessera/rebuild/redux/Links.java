package dev.nthings.tessera.rebuild.redux;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.span;

import dev.nthings.tessera.core.AriaCurrent;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Transition;
import dev.nthings.tessera.document.PageAddress;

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
            .fontSize(CssLength.rem(1))
            .px(CssLength.rem(0.6))
            .py(CssLength.rem(0.4));
    if (here.isCurrent(href)) {
      link.ariaCurrent(AriaCurrent.PAGE);
    }
    return link;
  }
}
