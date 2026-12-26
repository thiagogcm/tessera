package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.OutlineHeading;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.PageScript;
import java.util.List;

/// The headings of a page along a trace that steps aside at 45 degrees for the nested ones. A lime
/// via sits on the section being read.
public final class Contents {
  private static final PageScript SPY =
      PageScript.fromResource("contents", Contents.class, "/dev/nthings/site/scripts/contents.js");

  private Contents() {}

  /// The contents of the page it is placed in, or nothing when the page has fewer than two
  /// headings.
  public static DocumentContent of() {
    return Documents.late(context -> {
      var headings =
          context.headings().stream()
              .filter(heading -> heading.level() == 2 || heading.level() == 3)
              .toList();
      if (headings.size() < 2) {
        return empty();
      }
      context.contributeScript(SPY);
      return new Trace(headings);
    });
  }

  private record Trace(List<OutlineHeading> headings) implements Scope {
    private static final Anchor CURRENT = Anchor.named("contents-current");

    @Override
    public String scopeName() {
      return "contents";
    }

    @Override
    public void configureScope(ScopeStyle scope) {
      scope
          .root(s -> s.styles(Look.label()))
          .select(
              ":scope summary",
              s ->
                  s.cursor(Cursor.POINTER)
                      .border(Border.solid(px(2), Look.RULE))
                      .px(rem(0.875))
                      .py(rem(0.625)))
          .select(":scope .track", s -> s.relative().ps(px(8)))
          .select(":scope details[open] .track", s -> s.mt(rem(0.75)))
          .select(":scope .track > strong", s -> s.block().fontWeight(680).mb(rem(0.75)))
          .on(
              Reading.FRAME.below(Reading.OUTLINE_WIDTH),
              narrow -> narrow.select(":scope .track > strong", s -> s.hidden()))
          .select(":scope ol", s -> s.listStyleNone())
          .select(
              ":scope li",
              s ->
                  s.relative()
                      .ps(rem(1.125))
                      .py(rem(0.3125))
                      .borderInlineStart(Border.solid(px(2), Look.TRACE)))
          .select(":scope li.nested", s -> s.ms(px(12)))
          .select(":scope li.in, :scope li.out", s -> s.mt(px(12)))
          .select(
              ":scope .jog",
              s -> s.absolute().insetBlockStart(px(-13)).stroke(Look.TRACE).strokeWidth(px(2)))
          .select(":scope .in > .jog", s -> s.insetInlineStart(px(-14)))
          .select(":scope .out > .jog", s -> s.insetInlineStart(px(-2)))
          .select(
              ":scope a",
              s ->
                  s.block()
                      .textColor(Tokens.TEXT_MUTED)
                      .textDecorationNone()
                      .textWrap(TextWrap.BALANCE)
                      .on(State.HOVER, h -> h.textColor(Tokens.TEXT_PRIMARY)))
          .select(
              ":scope a[aria-current]",
              s -> s.textColor(Tokens.TEXT_PRIMARY).fontWeight(680).anchorName(CURRENT))
          .select(
              ":scope .via",
              s ->
                  s.absolute()
                      .positionAnchor(CURRENT)
                      .insetBlockStart(CssLength.anchor(CssLength.AnchorSide.CENTER))
                      .insetInlineStart(CssLength.anchor(CssLength.AnchorSide.LEFT))
                      .translate(Translation.of(rem(-1.6875), CssLength.pct(-50)))
                      .inlineSize(px(16))
                      .blockSize(px(16))
                      .rounded(Tokens.RADIUS_FULL)
                      .bg(Look.SIGNAL)
                      .border(Border.solid(px(4), Look.SIGNAL_INK))
                      .hidden()
                      .transition(
                          Transition.of(CssDuration.ms(260), Easing.easeOut(), Animatable.INSET)
                              .whenMotionSafe()))
          .select(":scope:has(a[aria-current]) .via", s -> s.block());
    }

    @Override
    public TagElement expand(ViewContext context) {
      var list = ol();
      var nested = false;
      for (var heading : headings) {
        var deeper = heading.level() == 3;
        var item = li();
        if (deeper != nested) {
          item.child(
              Svg.drawing(14, 14)
                  .ariaHidden(true)
                  .attr("class", "jog")
                  .child(Svg.path(deeper ? "M1 0V1L13 13V14" : "M13 0V1L1 13V14")));
        }
        if (deeper) {
          item.attr("class", nested ? "nested" : "nested in");
        } else if (nested) {
          item.attr("class", "out");
        }
        list.child(item.child(a(heading.target(), heading.title())));
        nested = deeper;
      }
      return nav(details(
                  summary("On this page"),
                  div(strong("On this page"), list, div().attr("class", "via"))
                      .attr("class", "track"))
              .attr("class", "outline"))
          .ariaLabel("On this page");
    }
  }
}
