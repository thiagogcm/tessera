package dev.nthings.site.lab.otlp;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.pct;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;
import static dev.nthings.tessera.css.CssLength.zero;

import dev.nthings.site.design.Look;
import dev.nthings.site.lab.otlp.Station.Wire;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.SharedView.Controls;
import dev.nthings.tessera.browser.event.AnimationEvent;
import dev.nthings.tessera.browser.event.Events;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.css.Border;
import java.util.Map;
import java.util.function.Consumer;

/// The gateway as a circuit: its parts with the numbers they report, and the wires between them. A
/// wire carries a signal whenever telemetry moves along it.
///
/// @param pulses the signals currently travelling along the wires
record Circuit(
    Station.Counts counts, Backend.Mode mode, Settings settings, Map<Wire, IntoElement> pulses)
    implements Scope {

  private static final Container FRAME = Container.named("circuit", Container.Type.INLINE_SIZE);

  /// How long a signal takes along a wire.
  private static final int PULSE = 700;

  // Half the width of a wire, its bend, and how much the edges of a bend differ, in pixels.
  private static final double HALF = 1;
  private static final double BEND = 12;
  private static final double SLANT = 0.41;

  private static final CssLength SIGNAL = px(36);

  /// The height of the second row, whose wires run through its middle.
  private static final CssLength SECOND = rem(5.75);

  private static final Keyframes ACROSS =
      Keyframes.named("circuit-across")
          .start(s -> s.insetInlineStart(zero().minus(SIGNAL)))
          .end(s -> s.insetInlineStart(pct(100)));

  /// Down the rail of the stacked parts.
  private static final Keyframes DOWN =
      Keyframes.named("circuit-down")
          .start(s -> s.insetBlockStart(rem(-2)))
          .end(s -> s.insetBlockStart(rem(1)));

  @Override
  public String scopeName() {
    return "circuit";
  }

  @Override
  public String scopeId() {
    return "circuit";
  }

  @Override
  public TagElement expand(ViewContext context) {
    var rest = settings.share() + " % of the rest";
    var keeps =
        settings.errors() && settings.slow()
            ? "errors, slow ones and " + rest
            : settings.errors()
                ? "errors and " + rest
                : settings.slow() ? "slow ones and " + rest : rest;
    return div(
        div(
                part("shop", counts.sent(), "traces sent", empty()),
                wire(Wire.SHOP),
                part("filter", counts.filtered(), "health probes dropped", empty()),
                wire(Wire.FILTER),
                part("map", counts.masked(), "user ids masked", empty()),
                wire(Wire.MASK),
                part(
                    "tail_sampler",
                    counts.held(),
                    "held until complete",
                    p(counts.kept() + " kept, " + counts.dropped() + " not")
                        .attr("title", "Keeps " + keeps)),
                wire(Wire.SAMPLER),
                part(
                    "queue",
                    kilobytes(counts.queuedBytes()),
                    "KB waiting",
                    fill(counts.queuedBytes())),
                wire(Wire.QUEUE),
                backend(),
                elbow("out", Wire.RATES),
                part("span_metrics", counts.spans(), "spans counted, sampled or not", empty())
                    .attr("data-second", "rates"),
                wire(Wire.RATES_QUEUE).attr("data-second", "wire"),
                part("queue", kilobytes(counts.rateQueuedBytes()), "KB of metrics", empty())
                    .attr("data-second", "queue"),
                elbow("back", Wire.RATES_QUEUE))
            .attr("class", "parts"));
  }

  private TagElement backend() {
    var state =
        switch (mode) {
          case UP -> "Up";
          case DELAY_PAYMENT -> "Payment spans delayed";
          case DOWN -> "Down, " + counts.refusals() + " requests refused";
        };
    var part = part("backend", counts.delivered(), "traces delivered", p(state));
    return mode == Backend.Mode.DOWN ? part.boolAttr("data-down") : part;
  }

  private static String kilobytes(long bytes) {
    return Math.round(bytes / 102.4) / 10.0 + "";
  }

  private static TagElement part(String name, Object count, String about, IntoElement extra) {
    return div(h3(name), p(strong(String.valueOf(count)), text(" " + about)), extra)
        .attr("class", "part");
  }

  /// How full the queue is.
  private static TagElement fill(long bytes) {
    var share = Math.min(100, 100.0 * bytes / Backend.CAPACITY);
    return div(div().live(s -> s.inlineSize(pct(share))))
        .attr("class", "fill")
        .attr("title", "Holds up to " + Backend.CAPACITY / 1024 + " KB");
  }

  private TagElement wire(Wire wire) {
    return div(signal(wire)).attr("class", "wire").ariaHidden(true);
  }

  private TagElement elbow(String way, Wire wire) {
    return div(signal(wire)).attr("class", "elbow " + way).ariaHidden(true);
  }

  private IntoElement signal(Wire wire) {
    return pulses.getOrDefault(wire, empty());
  }

  static IntoElement pulse(Controls wiring, int sequence, Runnable finish) {
    return wiring.bind(
        () -> div(),
        _ -> {
          Consumer<AnimationEvent> done =
              event -> {
                if (event.matches(ACROSS) || event.matches(DOWN)) finish.run();
              };
          return LiveElement.of(div().attr("class", "signal"))
              .on(Events.ANIMATIONEND, done)
              .on(Events.ANIMATIONCANCEL, done)
              .key("signal" + sequence);
        });
  }

  // --- Look ---------------------------------------------------------------------------------

  @Override
  public void configureScope(ScopeStyle scope) {
    scope
        .root(s -> s.container(FRAME))
        .select(
            ":scope .part",
            s ->
                s.relative()
                    .minInlineSize(zero())
                    .bg(Look.PACKAGE)
                    .border(Border.solid(px(2), Look.PACKAGE_EDGE))
                    .px(rem(0.75))
                    .py(rem(0.625)))
        .select(
            ":scope h3",
            s ->
                s.fontFamily(Tokens.FONT_MONO)
                    .fontSize(rem(0.8125))
                    .fontStretch(80)
                    .fontWeight(700)
                    .letterSpacing(zero()))
        .select(
            ":scope p",
            s ->
                s.typography(Look.LABEL)
                    .fontSize(rem(0.8125))
                    .textColor(Tokens.TEXT_MUTED)
                    .tabularNums())
        .select(
            ":scope strong",
            s -> s.fontSize(rem(1.375)).fontWeight(680).textColor(Tokens.TEXT_PRIMARY))
        .select(":scope [data-down]", s -> s.borderColor(Tokens.STATUS_DANGER))
        .select(
            ":scope [data-down] p:last-child",
            s -> s.textColor(Tokens.STATUS_DANGER_TEXT).fontWeight(680))
        .select(
            ":scope .fill",
            s ->
                s.blockSize(px(6))
                    .mt(rem(0.375))
                    .bg(Tokens.SURFACE_SUBTLE)
                    .border(Border.hairline(Look.PACKAGE_EDGE)))
        .select(":scope .fill > div", s -> s.blockSize(pct(100)).bg(Look.TRACE))
        .select(
            ":scope .signal",
            s ->
                s.absolute()
                    .insetBlockStart(zero())
                    .insetBlockEnd(zero())
                    .inlineSize(SIGNAL)
                    .insetInlineStart(pct(100))
                    .bg(Look.SIGNAL)
                    .on(
                        Media.MOTION_SAFE,
                        m ->
                            m.animation(
                                Animation.of(ACROSS, CssDuration.ms(PULSE), Easing.easeInOut()))))
        .on(FRAME.atLeast(rem(58)), Circuit::wide)
        .on(FRAME.below(rem(58)), Circuit::narrow);
  }

  private static void wide(ScopeStyle scope) {
    var part = GridTrack.minmax(zero(), GridTrack.fr(1));
    var gap = rem(2.5);
    scope
        .select(
            ":scope .parts",
            s ->
                s.grid()
                    .gridColumns(
                        TrackList.of(part, gap, part, gap, part, gap, part, gap, part, gap, part))
                    .rowGap(rem(1.5)))
        .select(":scope .part", s -> s.flex().flexCol().minBlockSize(rem(7.5)))
        .select(":scope .part strong", s -> s.block().mt(rem(0.375)).lineHeight(1.1))
        .select(":scope .part > :nth-child(3)", s -> s.mt(CssLength.auto()))
        .select(
            ":scope .wire",
            s ->
                s.relative()
                    .selfCenter()
                    .blockSize(px(2 * HALF))
                    .bg(Look.TRACE)
                    .overflow(Overflow.CLIP))
        // The spans go to the metrics too, below the parts that only sample them.
        .select(
            ":scope [data-second=\"rates\"]",
            s -> s.gridColumn(GridPlacement.between(5, 8)).minBlockSize(SECOND))
        .select(":scope [data-second=\"wire\"]", s -> s.gridColumn(GridPlacement.at(8)))
        .select(
            ":scope [data-second=\"queue\"]",
            s -> s.gridColumn(GridPlacement.at(9)).minBlockSize(SECOND))
        .select(
            ":scope .elbow",
            s ->
                s.relative()
                    .gridRow(GridPlacement.at(2))
                    .mt(rem(-1.5))
                    .mb(SECOND.dividedBy(CssNumber.of(2)).minus(px(HALF)))
                    .bg(Look.TRACE)
                    .overflow(Overflow.CLIP))
        .select(
            ":scope .elbow.out",
            s ->
                s.gridColumn(GridPlacement.between(1, 5))
                    .ms(rem(2))
                    .clipPath(
                        CssShape.polygon(
                            point(zero(), zero()),
                            point(px(2), zero()),
                            point(px(2), up(1 + BEND + SLANT)),
                            point(px(1 + BEND + SLANT), up(2)),
                            point(pct(100), up(2)),
                            point(pct(100), up(0)),
                            point(px(1 + BEND - SLANT), up(0)),
                            point(zero(), up(1 + BEND - SLANT)))))
        .select(
            ":scope .elbow.back",
            s ->
                s.gridColumn(GridPlacement.between(10, 12))
                    .me(rem(2))
                    .clipPath(
                        CssShape.polygon(
                            point(up(0), zero()),
                            point(up(2), zero()),
                            point(up(2), up(1 + BEND + SLANT)),
                            point(up(1 + BEND + SLANT), up(2)),
                            point(zero(), up(2)),
                            point(zero(), up(0)),
                            point(up(1 + BEND - SLANT), up(0)),
                            point(up(0), up(1 + BEND - SLANT)))));
  }

  private static CssShape.Point point(CssLength x, CssLength y) {
    return new CssShape.Point(x, y);
  }

  /// `pixels` before the far edge.
  private static CssLength up(double pixels) {
    return pct(100).minus(px(pixels));
  }

  /// Stacked, the parts hang on one rail.
  private static void narrow(ScopeStyle scope) {
    scope
        .select(":scope .parts", s -> s.relative().grid().gap(rem(0.5)).ps(px(24)))
        .select(
            ":scope .parts::before",
            s ->
                s.content(CssContent.empty())
                    .absolute()
                    .insetBlockStart(rem(1.25))
                    .insetBlockEnd(rem(1.25))
                    .insetInlineStart(px(4))
                    .inlineSize(px(2))
                    .bg(Look.TRACE))
        .select(
            ":scope .part",
            s ->
                s.grid()
                    .gridColumns(TrackList.of(rem(7), GridTrack.fr(1)))
                    .colGap(rem(0.75))
                    .itemsCenter()
                    .py(rem(0.375)))
        .select(":scope .part strong", s -> s.fontSize(rem(1.0625)))
        .select(":scope .part > :nth-child(3)", s -> s.gridColumn(GridPlacement.at(2)))
        .select(
            ":scope .part::before",
            s ->
                s.content(CssContent.empty())
                    .absolute()
                    .insetBlockStart(rem(1))
                    .insetInlineStart(px(-21))
                    .inlineSize(px(21))
                    .blockSize(px(2))
                    .bg(Look.TRACE))
        .select(":scope .elbow", s -> s.hidden())
        // Between two parts lies nothing but the signal, which passes on the rail.
        .select(":scope .wire", s -> s.relative().mt(rem(-0.5)))
        .select(
            ":scope .signal",
            s ->
                s.insetInlineStart(px(-21))
                    .insetBlockStart(rem(1))
                    .insetBlockEnd(CssLength.auto())
                    .inlineSize(px(4))
                    .blockSize(rem(1))
                    .on(
                        Media.MOTION_SAFE,
                        m ->
                            m.animation(
                                Animation.of(DOWN, CssDuration.ms(PULSE), Easing.easeInOut()))));
  }
}
