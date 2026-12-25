package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.pct;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;
import static dev.nthings.tessera.css.CssLength.zero;

import dev.nthings.site.design.Look;
import dev.nthings.site.ecosystem.Defect;
import dev.nthings.site.ecosystem.Participant;
import dev.nthings.site.ecosystem.Rehearsal;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.css.Border;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/// The recorded runs of a small ecosystem, one for each defect of its server. The reader picks the
/// defect, and styles alone show its run, so the page needs no script for it.
public record Loop(List<Rehearsal> runs) implements Scope {
  private static final Container FRAME = Container.named("loop", Container.Type.INLINE_SIZE);

  /// The defect that the page shows first.
  private static final Defect FIRST = Defect.WIDER_GRANT;

  @Override
  public String scopeName() {
    return "loop";
  }

  @Override
  public void configureScope(ScopeStyle scope) {
    scope
        .root(s -> s.container(FRAME).px(CssLength.fluid(rem(1), CssLength.dvw(4), rem(3))))
        .select(":scope > div", s -> s.maxInlineSize(Look.PAGE).mx(CssLength.auto()))
        .select(
            ":scope fieldset",
            s ->
                s.flex()
                    .flexWrap()
                    .gap(rem(0.5))
                    .p(zero())
                    .pb(rem(1))
                    .border(Border.none())
                    .borderBlockEnd(Border.solid(px(2), Look.RULE)))
        .select(
            ":scope legend",
            s -> s.styles(Look.label()).textColor(Tokens.TEXT_MUTED).p(zero()).mb(rem(0.625)))
        .select(
            ":scope label",
            s ->
                s.styles(Look.label())
                    .relative()
                    .px(rem(0.75))
                    .py(rem(0.4375))
                    .textColor(Tokens.TEXT_MUTED)
                    .border(Border.hairline(Tokens.BORDER_SUBTLE))
                    .cursor(Cursor.POINTER)
                    .on(State.HOVER, h -> h.textColor(Tokens.TEXT_PRIMARY)))
        // The label is the button. The input over it keeps the keys and the focus.
        .select(
            ":scope label input",
            s ->
                s.absolute()
                    .inset(zero())
                    .m(zero())
                    .inlineSize(pct(100))
                    .blockSize(pct(100))
                    .appearance(Appearance.NONE)
                    .cursor(Cursor.POINTER))
        .select(
            ":scope label:has(:checked)",
            s -> s.bg(Look.SIGNAL).textColor(Look.SIGNAL_INK).borderColor(Look.SIGNAL))
        .select(":scope .run", s -> s.pt(rem(1.5)))
        .select(
            ":scope .run > p",
            s -> s.fontSize(rem(1.1875)).lineHeight(1.45).textWrap(TextWrap.PRETTY).mb(rem(2)))
        .select(":scope .parts", s -> s.grid().gap(rem(2.5)))
        .select(
            ":scope h3",
            s ->
                s.flex()
                    .flexWrap()
                    .itemsBaseline()
                    .justifyBetween()
                    .colGap(rem(1))
                    .pt(rem(0.625))
                    .pb(rem(0.625))
                    .borderBlockStart(Border.solid(px(3), Look.RULE))
                    .fontSize(rem(1.1875)))
        .select(
            ":scope h3 span",
            s -> s.styles(Look.label()).textColor(Tokens.TEXT_MUTED).letterSpacing(zero()))
        .select(":scope h3 .broken", s -> s.textColor(Tokens.STATUS_DANGER_TEXT))
        .select(":scope section + section", s -> s.mt(rem(2)))
        .select(":scope :is(ul,ol)", s -> s.listStyleNone())
        .select(
            ":scope .results li",
            s ->
                s.grid()
                    .gridColumns(TrackList.of(rem(3.5), GridTrack.minmax(zero(), GridTrack.fr(1))))
                    .py(rem(0.5))
                    .borderBlockStart(Border.hairline(Tokens.BORDER_SUBTLE))
                    .fontSize(Tokens.FONT_SIZE_SM)
                    .lineHeight(1.45))
        .select(
            ":scope .results li > :first-child",
            s -> s.styles(Look.label()).lineHeight(1.65).textColor(Tokens.TEXT_MUTED))
        .select(
            ":scope .results .broken > :first-child",
            s -> s.fontWeight(720).textColor(Tokens.STATUS_DANGER_TEXT))
        .select(
            ":scope .results small",
            s -> s.block().fontSize(Tokens.FONT_SIZE_XS).textColor(Tokens.TEXT_MUTED))
        .select(
            ":scope .record li",
            s ->
                s.grid()
                    .gridColumns(TrackList.of(rem(1.75), GridTrack.minmax(zero(), GridTrack.fr(1))))
                    .borderBlockStart(Border.hairline(Tokens.BORDER_SUBTLE))
                    .fontSize(Tokens.FONT_SIZE_SM)
                    .lineHeight(1.45))
        .select(":scope .record li > :not(.lanes)", s -> s.py(rem(0.4375)))
        .select(
            ":scope .number",
            s -> s.styles(Look.label()).lineHeight(1.55).tabularNums().textColor(Tokens.TEXT_MUTED))
        .select(":scope .who", s -> s.styles(Look.label()).block().textColor(Tokens.TEXT_MUTED))
        .select(":scope .nested .call", s -> s.ps(rem(1)))
        .select(":scope .answer", s -> s.block().fontWeight(620).textColor(Tokens.TEXT_PRIMARY))
        .select(
            ":scope .contradicts",
            s ->
                s.shadow(Shadow.inset(zero(), zero(), zero(), Tokens.STATUS_DANGER).offsetX(px(3))))
        .select(":scope .contradicts > .number", s -> s.ps(rem(0.625)))
        .select(
            ":scope .contradicts strong",
            s -> s.block().fontWeight(680).textColor(Tokens.STATUS_DANGER_TEXT))
        .select(":scope :is(.lanes,.heads)", s -> s.hidden())
        .on(
            FRAME.atLeast(rem(60)),
            wide ->
                wide.select(
                        ":scope .parts",
                        s ->
                            s.gridColumns(
                                    TrackList.of(
                                        GridTrack.minmax(zero(), GridTrack.fr(5)),
                                        GridTrack.minmax(zero(), GridTrack.fr(8))))
                                .colGap(rem(3.5)))
                    .select(
                        ":scope .record :is(li,.heads)",
                        s ->
                            s.gridColumns(
                                TrackList.of(
                                    rem(1.75), GridTrack.minmax(zero(), GridTrack.fr(1)), rem(24))))
                    .select(
                        ":scope .heads",
                        s ->
                            s.grid()
                                .styles(Look.label())
                                .fontSize(Tokens.FONT_SIZE_XS)
                                .textColor(Tokens.TEXT_MUTED)
                                .pb(rem(0.375)))
                    .select(
                        ":scope .heads > div",
                        s ->
                            s.grid()
                                .gridColumn(GridPlacement.at(3))
                                .gridColumns(TrackList.equal(6))
                                .textAlign(TextAlign.CENTER))
                    .select(
                        ":scope .lanes", s -> s.grid().gridColumns(TrackList.equal(12)).relative())
                    .select(
                        ":scope .lane",
                        s ->
                            s.gridRow(GridPlacement.at(1))
                                .borderInlineStart(Border.hairline(Tokens.BORDER_SUBTLE)))
                    .select(
                        ":scope .wire",
                        s ->
                            s.gridRow(GridPlacement.at(1))
                                .relative()
                                .selfCenter()
                                .blockSize(px(2))
                                .bg(Look.TRACE))
                    .select(
                        ":scope .wire::before, :scope .wire::after",
                        s ->
                            s.content(CssContent.empty())
                                .absolute()
                                .insetBlockStart(px(-4))
                                .inlineSize(px(10))
                                .blockSize(px(10))
                                .border(Border.solid(px(2), Look.TRACE))
                                .rounded(pct(50))
                                .bg(Tokens.SURFACE_CANVAS))
                    .select(":scope .wire::before", s -> s.insetInlineStart(px(-5)))
                    .select(":scope .wire::after", s -> s.insetInlineEnd(px(-5)))
                    // The end that is called is filled.
                    .select(":scope .right::after, :scope .left::before", s -> s.bg(Look.TRACE))
                    .select(
                        ":scope .contradicts .wire, :scope .contradicts .right::after, :scope .contradicts .left::before",
                        s -> s.bg(Tokens.STATUS_DANGER))
                    .select(
                        ":scope .contradicts .wire::before, :scope .contradicts .wire::after",
                        s -> s.borderColor(Tokens.STATUS_DANGER)));
    for (var run : runs) {
      scope.select(":scope:not(:has(." + pick(run) + ":checked)) ." + shown(run), s -> s.hidden());
    }
  }

  private static String pick(Rehearsal run) {
    return "pick-" + run.defect().ordinal();
  }

  private static String shown(Rehearsal run) {
    return "run-" + run.defect().ordinal();
  }

  @Override
  public TagElement expand(ViewContext context) {
    var picks = fieldset(legend("What is wrong with the server"));
    for (var run : runs) {
      picks.child(
          label(
              input(InputType.RADIO)
                  .attr("name", "defect")
                  .attr("class", pick(run))
                  .initialChecked(run.defect() == FIRST),
              text(run.defect().title)));
    }
    return div(div(picks).children(runs.stream().map(Loop::run)));
  }

  private static TagElement run(Rehearsal run) {
    var checks = run.checks().stream().filter(Rehearsal.Check::holds).count();
    var claims = run.claims().stream().filter(Rehearsal.Claim::holds).count();
    return div(
            p(run.defect().description),
            div(
                    div(
                        section(
                            title("The server on its own", checks, run.checks().size()),
                            ul().attr("class", "results")
                                .children(
                                    run.checks().stream()
                                        .map(check -> result(check.holds(), span(check.text()))))),
                        section(
                            title("The complete flow", claims, run.claims().size()),
                            ul().attr("class", "results")
                                .children(run.claims().stream().map(Loop::claim)))),
                    record(run))
                .attr("class", "parts"))
        .attr("class", "run " + shown(run));
  }

  private static TagElement title(String text, long holding, int all) {
    return h3(
        text(text),
        text(" "),
        span(holding + " of " + all + " hold").attr("class", holding == all ? "all" : "broken"));
  }

  private static TagElement result(boolean holds, TagElement text) {
    return li(span(holds ? "Holds" : "Broken"), text).attr("class", holds ? "holds" : "broken");
  }

  private static TagElement claim(Rehearsal.Claim claim) {
    var source = claim.source();
    return result(
        claim.holds(),
        span(
            text(claim.text()),
            small(
                source.url() == null ? text(source.title()) : a(source.url(), source.title()),
                text(", shown by call " + claim.evidence()))));
  }

  private static TagElement record(Rehearsal run) {
    var calls = ol();
    for (var event : run.events()) {
      var broken =
          run.claims().stream()
              .filter(claim -> !claim.holds() && claim.evidence() == event.number())
              .findFirst()
              .orElse(null);
      var call =
          div(
                  span(event.from().title + " to " + event.to().title.toLowerCase(Locale.ROOT))
                      .attr("class", "who"),
                  span(event.asks()),
                  span(event.answer()).attr("class", "answer"))
              .attr("class", "call");
      if (broken != null) {
        call.child(strong("This breaks: " + broken.text()));
      }
      var row = li(span(event.number() + "").attr("class", "number"), call, lanes(event));
      if (event.nested() || broken != null) {
        row.attr("class", event.nested() ? "nested" : "contradicts");
      }
      calls.child(row);
    }
    var heads =
        div().children(Stream.of(Participant.values()).map(participant -> span(participant.title)));
    return section(
            h3("What the run recorded"), div(heads).attr("class", "heads").ariaHidden(true), calls)
        .attr("class", "record");
  }

  /// The call as a wire between two of the lanes, which run through every row.
  private static TagElement lanes(Rehearsal.Event event) {
    var from = event.from().ordinal();
    var to = event.to().ordinal();
    var lanes = div().attr("class", "lanes").ariaHidden(true);
    IntStream.range(0, Participant.values().length)
        .forEach(lane ->
            lanes.child(span().attr("class", "lane").gridColumn(GridPlacement.at(middle(lane)))));
    return lanes.child(
        span()
            .attr("class", from < to ? "wire right" : "wire left")
            .gridColumn(
                GridPlacement.between(middle(Math.min(from, to)), middle(Math.max(from, to)))));
  }

  /// The grid line through the middle of a lane, which is two columns wide.
  private static int middle(int lane) {
    return 2 * lane + 2;
  }
}
