package dev.nthings.site.lab.otlp;

import static dev.nthings.site.lab.BenchFrame.choice;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import module dev.nthings.tessera;
import module dev.nthings.tessera.browser;
import module java.base;

import dev.nthings.otlp4j.model.TraceId;
import dev.nthings.otlp4j.model.TracesData;
import dev.nthings.site.design.Look;
import dev.nthings.site.lab.BenchFrame;
import dev.nthings.site.lab.otlp.Station.Wire;
import org.jspecify.annotations.Nullable;

/// A gateway on the bench. A shop sends traces through it to a backend, and the reader decides what
/// happens in the shop, what the sampler keeps and whether the backend is there. The page publishes
/// the bench with the traces of one run at build time, and the same class runs it in the browser.
public final class OtlpBench {
  /// The launcher that the published page shows where the running bench reports its status.
  private Content starter = empty();

  /// The name of the view of the browser image.
  public static final String VIEW = "otlp";

  private static final int LISTED = 10;

  /// How often the bench shows what the threads of the gateway did.
  private static final Duration REFRESH = Duration.ofMillis(80);

  private final Station station;
  private final Shop shop;
  private final Random random;

  /// What the thread of the shop does next, apart from its regular traffic.
  private final BlockingQueue<BlockingTask> orders = new LinkedBlockingQueue<>();

  /// A flow counter can advance several times while one signal is on screen.
  private final Map<Wire, Integer> seen = new EnumMap<>(Wire.class);

  private final Map<Wire, Integer> travelling = new EnumMap<>(Wire.class);
  private boolean motion;
  private Settings settings = Settings.FIRST;
  private int traffic = 1;
  private final ElementRef inspector = ElementRef.scoped("selected-trace");
  private @Nullable CheckoutChart history;
  private @Nullable TracePlot plot;
  private static final String INSPECTOR = "nthings.otlp.inspector";
  private boolean bytes;
  private final OperationReport operations = new OperationReport();
  private boolean refreshing;
  private final Effect.Resource<BrowserServices> shopServices = Effect.resource(this::start);

  OtlpBench() {
    this(new Random(), Duration.ofMillis(60), OtlpBench::now);
  }

  private OtlpBench(Random random, Duration latency, java.util.function.LongSupplier clock) {
    this.random = random;
    this.shop = new Shop(random, clock);
    this.station = new Station(latency);
  }

  private static long now() {
    var now = Instant.now();
    return TimeUnit.SECONDS.toNanos(now.getEpochSecond()) + now.getNano();
  }

  /// The bench as plain markup, for the page as published. `start`, the control that brings it to
  /// life, sits where the running bench shows its status.
  public static Content still(Content start) {
    // Run the shop for a minute on a fixed clock, including a lunchtime rush and a declined
    // card. This uses the same gateway and pre-sampling measurements as the live page.
    var clock = new AtomicLong(1_800_014_400_000_000_000L);
    var bench = new OtlpBench(new Random(11), Duration.ZERO, clock::get);
    try {
      bench.station.open(bench.settings);
      for (int second = 0; second < 60; second++) {
        clock.addAndGet(TimeUnit.SECONDS.toNanos(1));
        boolean rush = second >= 32 && second < 44;
        int orders = (rush ? 5 : 1) + bench.random.nextInt(3);
        for (int i = 0; i < orders; i++) {
          bench.place(bench.shop.any());
        }
      }
      bench.place(Shop.Event.DECLINED);
      bench.station.flush(Duration.ofSeconds(20));
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("The build stopped the bench", interrupted);
    } finally {
      bench.station.close();
    }
    bench.history =
        new CheckoutChart(
            bench.station, () -> TimeUnit.NANOSECONDS.toSeconds(clock.get()), bench::inspect);
    bench.starter = start;
    return bench.render();
  }

  LiveComponent view() {
    return _ -> fragment(render(), Live.effect("shop", shopServices));
  }

  private BrowserServices start(BrowserServices services) {
    bytes =
        services.sessionStorage().read(INSPECTOR) instanceof BrowserStorage.Present(var tab)
            && tab.equals("bytes");
    motion = services.matchesMedia(Media.MOTION_SAFE);
    services.onMediaChange(
        Media.MOTION_SAFE,
        enabled -> {
          motion = enabled;
          travelling.clear();
          seen.putAll(station.flows());
        });
    services.onDispose(station.onChange(() -> changed(services)));
    services.onDispose(() -> refreshing = false);
    services.thread(this::trade);
    return services;
  }

  // --- The shop -----------------------------------------------------------------------------

  /// Runs the shop, on a thread of its own: it waits for the next order, or for the time the next
  /// one is due.
  private void trade() throws InterruptedException {
    try {
      station.open(settings);
      for (var trace : PageLoad.read(random)) {
        send(trace);
      }
      while (true) {
        var next =
            traffic == 0 ? orders.take() : orders.poll(1_000_000 / traffic, TimeUnit.MICROSECONDS);
        if (next == null) {
          station.send(shop.trace(shop.any()));
        } else {
          next.run();
        }
      }
    } finally {
      station.close();
    }
  }

  /// Sends a trace and shows it.
  private void place(Shop.Event event) throws InterruptedException {
    send(shop.trace(event));
  }

  private void send(TracesData trace) throws InterruptedException {
    station.inspect(station.send(trace));
  }

  private void change(Settings next) {
    settings = next;
    orders.add(() -> station.open(next));
  }

  private void traffic(int perSecond) {
    traffic = perSecond;
    // Ends a wait for an order, so that the new rate counts from now.
    orders.add(() -> {});
  }

  private void inspect(Journey journey) {
    station.inspect(journey);
    var services = shopServices.get();
    services.afterRender(() -> {
      var detail = services.element(inspector);
      detail.focus();
      detail.scrollIntoView();
    });
  }

  /// Render at most once per interval, even when several spans arrive at once.
  private void changed(BrowserServices services) {
    if (!refreshing) {
      refreshing = true;
      services.timeout(REFRESH, () -> refreshing = false);
    }
  }

  /// Starts a signal only for new traffic. The animation itself frees the wire for the next render,
  /// whether it finishes or is cancelled by a change in layout.
  private Map<Wire, Content> pulses() {
    if (!motion) return Map.of();
    var signals = new EnumMap<Wire, Content>(Wire.class);
    station
        .flows()
        .forEach((wire, count) -> {
          if (count > seen.getOrDefault(wire, 0)) {
            travelling.putIfAbsent(wire, count);
            seen.put(wire, count);
          }
          var sequence = travelling.get(wire);
          if (sequence != null) {
            signals.put(wire, Circuit.pulse(sequence, () -> travelling.remove(wire, sequence)));
          }
        });
    return signals;
  }

  // --- Markup -------------------------------------------------------------------------------

  private Content render() {
    var counts = station.counts();
    var state =
        Live.when(
            () -> starter,
            _ ->
                BenchFrame.status(
                    counts.sent() + " traces with " + counts.spans() + " spans sent"));
    if (history == null) {
      history = new CheckoutChart(station, () -> System.currentTimeMillis() / 1000, this::inspect);
    }
    var latest = station.latest(LISTED);
    var shown = station.inspected();
    var selected = shown == null ? TraceId.NONE : shown.id();
    return new Bench(
        div(
            div(h2("A gateway, its sender and its backend"), state).attr("class", "bar"),
            controls(),
            new Circuit(counts, station.backend().mode(), settings, pulses()),
            history.markup(selected),
            div(
                    section(list(latest, selected)).attr("class", "list").ariaLabel("Traces"),
                    section(history.returnLink(), detail(shown))
                        .id(inspector)
                        .tabIndex(-1)
                        .attr("class", "trace")
                        .ariaLabel("Selected trace"))
                .attr("class", "work"),
            div(
                    section(
                            h3("What the backend knows without the traces"),
                            p(
                                "span_metrics counts every span before the sampler, so the rates stay"
                                    + " right when most traces are gone. Expand a duration chart for the bucket counts."),
                            operations.show(station.operations()))
                        .attr("class", "rates"),
                    section(
                            h3("The Java that runs here"),
                            p(
                                "Change what the sampler keeps, and the gateway is replaced by one with"
                                    + " the new rules. The old one delivers what it holds first."),
                            CodeBlock.of(settings.java())
                                .language("java")
                                .plain()
                                .scopeId("wiring")
                                .scopeStyles(BenchFrame.compactCode()))
                        .attr("class", "code"))
                .attr("class", "below")));
  }

  // --- Controls -----------------------------------------------------------------------------

  private Content controls() {
    var controls =
        div(
                group(
                    "Send",
                    order("An order", Shop.Event.ORDER),
                    order("A declined card", Shop.Event.DECLINED),
                    order("A slow one", Shop.Event.SLOW),
                    order("A health probe", Shop.Event.PROBE)),
                group(
                    "Traffic",
                    rate("None", 0),
                    rate("1 / s", 1),
                    rate("10 / s", 10),
                    rate("50 / s", 50)),
                group(
                    "Sampler keeps",
                    toggle(
                        "Errors",
                        settings.errors(),
                        () ->
                            change(
                                new Settings(
                                    !settings.errors(), settings.slow(), settings.share()))),
                    toggle(
                        "Over 1 s",
                        settings.slow(),
                        () ->
                            change(
                                new Settings(
                                    settings.errors(), !settings.slow(), settings.share())))),
                group("And of the others", share("None", 0), share("10 %", 10), share("All", 100)),
                group(
                    "Backend",
                    backend("Up", Backend.Mode.UP),
                    backend("Delay payment", Backend.Mode.DELAY_PAYMENT),
                    backend("Down", Backend.Mode.DOWN)))
            .attr("class", "controls");
    if (station.backend().mode() == Backend.Mode.DELAY_PAYMENT) {
      controls.child(
          small("Payment spans wait in the export queue. Choose Up to release them.")
              .role(Role.STATUS));
    }
    return controls;
  }

  private Content backend(String label, Backend.Mode mode) {
    var backend = station.backend();
    return toggle(label, backend.mode() == mode, () -> backend.set(mode));
  }

  private static TagElement group(String name, Content... buttons) {
    return div(
            span(name).attr("class", "name"),
            div().children(List.of(buttons)).attr("class", "keys"))
        .attr("class", "group")
        .role(Role.GROUP)
        .ariaLabel(name);
  }

  private Content order(String label, Shop.Event event) {
    return choice(label).onClick(() -> orders.add(() -> place(event)));
  }

  private Content rate(String label, int perSecond) {
    return toggle(label, traffic == perSecond, () -> traffic(perSecond));
  }

  private Content share(String label, int share) {
    return toggle(
        label,
        settings.share() == share,
        () -> change(new Settings(settings.errors(), settings.slow(), share)));
  }

  private static Content toggle(String label, boolean on, Runnable action) {
    return choice(label).ariaPressed(on).onClick(action);
  }

  // --- Traces -------------------------------------------------------------------------------

  private Content list(List<Journey> latest, TraceId selected) {
    return fragment(
        h3("Latest traces"),
        ol().children(latest.stream().map(journey -> entry(journey, selected)).toList()));
  }

  private Content entry(Journey journey, TraceId selected) {
    var root = journey.root();
    var control =
        choice("")
            .children(
                span(root.name()).attr("class", "name"),
                span(TraceView.time(journey.duration())).attr("class", "time"),
                span((journey.failed() ? "Error, " : "") + Journey.service(journey.sent(), root))
                    .attr("class", journey.failed() ? "service failed" : "service"),
                span(journey.state().label).attr("class", "state"))
            .attr("data-state", journey.state().name());
    if (journey.id().equals(selected)) {
      control.ariaCurrent(AriaCurrent.TRUE);
    }
    return li(control.onClick(() -> inspect(journey))).key(journey.id().toString());
  }

  private Content detail(@Nullable Journey journey) {
    if (journey == null) {
      return p("The gateway starts.");
    }
    if (plot == null || plot.index.sent != journey.sent()) {
      plot = new TracePlot(new TraceIndex(journey.sent()));
    }
    var expired = station.journey(journey.id()) == null;
    return new TraceView(journey, plot, bytes, this::showBytes, expired).markup();
  }

  private void showBytes(boolean show) {
    bytes = show;
    var storage = shopServices.get().sessionStorage();
    if (show) storage.write(INSPECTOR, "bytes");
    else storage.remove(INSPECTOR);
  }

  // --- Look ---------------------------------------------------------------------------------

  private record Bench(TagElement content) implements Scope {
    private static final Container FRAME =
        Container.named("otlp-bench", Container.Type.INLINE_SIZE);

    /// How long the sampler holds a trace, as a line that fills.
    private static final Keyframes HOLD =
        Keyframes.named("otlp-hold")
            .start(s -> s.inlineSize(zero()))
            .end(s -> s.inlineSize(pct(100)));

    @Override
    public String scopeName() {
      return "otlp-bench";
    }

    @Override
    public String scopeId() {
      return "bench";
    }

    @Override
    public TagElement expand(ViewContext context) {
      return content;
    }

    @Override
    public void configureScope(ScopeStyle scope) {
      BenchFrame.style(scope);
      controls(scope);
      list(scope);
      trace(scope);
      tables(scope);
      scope
          .root(s -> s.container(FRAME))
          .select(
              ":scope .history select",
              s ->
                  s.minInlineSize(zero())
                      .maxInlineSize(pct(100))
                      .bg(Look.PACKAGE)
                      .textColor(Tokens.TEXT_PRIMARY)
                      .p(rem(.5))
                      .border(Border.solid(px(1), Look.PACKAGE_EDGE)))
          .select(
              ":scope .history button[aria-disabled=true]",
              s -> s.textColor(Tokens.TEXT_MUTED).cursor(Cursor.NOT_ALLOWED))
          .select(":scope .bar h2", s -> s.fontSize(rem(1.25)))
          .select(":scope h3", s -> s.fontSize(rem(1.0625)))
          .select(":scope :is(.work, .below)", s -> s.grid().gap(rem(2)).mt(rem(2.5)))
          .select(":scope section", s -> s.minInlineSize(zero()))
          .select(
              ":scope :is(.below > section > p, .story p, .nothing)",
              s ->
                  s.fontSize(Tokens.FONT_SIZE_SM)
                      .textColor(Tokens.TEXT_MUTED)
                      .textWrap(TextWrap.PRETTY)
                      .maxInlineSize(rem(40)))
          .select(":scope .below > section > p", s -> s.mt(rem(0.375)))
          .select(":scope .below > section > :nth-child(3)", s -> s.mt(rem(1)))
          // The published page shows its traces like any other text, though nothing can be pressed.
          .select(":scope :is(.list, .waterfall) button:disabled", s -> s.opacity(1))
          .select(
              ":scope :is(.list, .waterfall) button:not([aria-current], :disabled)",
              s ->
                  s.on(
                      State.anyOf(State.HOVER, State.FOCUS_VISIBLE),
                      h -> h.bg(Tokens.SURFACE_SUBTLE)))
          .select(":scope .failed", s -> s.textColor(Tokens.STATUS_DANGER_TEXT))
          .select(
              ":scope .service",
              s -> s.fontSize(rem(0.8125)).fontWeight(400).textColor(Tokens.TEXT_MUTED))
          .select(":scope .service.failed", s -> s.textColor(Tokens.STATUS_DANGER_TEXT))
          .on(
              FRAME.atLeast(rem(58)),
              wide ->
                  wide.select(
                          ":scope .work",
                          s ->
                              s.gridColumns(TrackList.of(rem(23), GridTrack.flexible()))
                                  .gap(rem(3)))
                      .select(
                          ":scope .list",
                          s ->
                              s.selfStart()
                                  .sticky()
                                  .insetBlockStart(rem(7))
                                  .maxBlockSize(dvh(100).minus(rem(8)))
                                  .overflowY(Overflow.AUTO))
                      .select(
                          ":scope .below",
                          s ->
                              s.gridColumns(
                                      TrackList.of(GridTrack.flexible(), GridTrack.flexible()))
                                  .gap(rem(3))));
    }

    private static void controls(ScopeStyle scope) {
      scope
          .select(
              ":scope .controls", s -> s.flex().flexWrap().colGap(rem(2)).rowGap(rem(1)).mb(rem(2)))
          .select(
              ":scope .group .name",
              s -> s.block().typography(Look.LABEL).textColor(Tokens.TEXT_MUTED).mb(rem(0.375)))
          .select(":scope .keys", s -> s.flex().flexWrap())
          .select(":scope .keys button", s -> s.me(px(-1)))
          .select(
              ":scope :is(.keys, .list, .waterfall) button:not([aria-pressed=\"true\"], [aria-current])",
              s -> s.textColor(Tokens.TEXT_PRIMARY))
          .on(
              FRAME.below(rem(58)),
              narrow ->
                  narrow
                      .select(":scope button", s -> s.minBlockSize(rem(2.75)))
                      // The bar of a span gets a line of its own.
                      .select(
                          ":scope .waterfall button",
                          s ->
                              s.gridColumns(
                                      TrackList.of(GridTrack.flexible(), GridTrack.maxContent()))
                                  .rowGap(rem(0.25)))
                      .select(
                          ":scope .track",
                          s ->
                              s.gridColumn(GridPlacement.between(1, -1))
                                  .gridRow(GridPlacement.at(2))));
    }

    private static void list(ScopeStyle scope) {
      scope
          .select(":scope .list ol", s -> s.listStyleNone().mt(rem(0.75)))
          .select(
              ":scope .list button",
              s ->
                  s.relative()
                      .grid()
                      .gridColumns(TrackList.of(GridTrack.flexible(), GridTrack.maxContent()))
                      .inlineSize(pct(100))
                      .colGap(rem(1))
                      .textAlign(TextAlign.START)
                      .border(Border.none())
                      .borderBlockEnd(Border.hairline(Tokens.BORDER_SUBTLE))
                      .px(rem(0.625)))
          .select(
              ":scope .list button[aria-current] :is(.service, .state, .time)",
              s -> s.textColor(Look.SIGNAL_INK))
          .select(":scope .list .name", s -> s.fontWeight(640))
          .select(
              ":scope :is(.time, .state)",
              s -> s.textAlign(TextAlign.END).tabularNums().textColor(Tokens.TEXT_MUTED))
          .select(":scope .state", s -> s.fontSize(rem(0.8125)))
          .select(
              ":scope [data-state=\"DELIVERED\"] .state",
              s -> s.textColor(Tokens.TEXT_PRIMARY).fontWeight(640))
          .select(
              ":scope [data-state=\"HELD\"]::after",
              s ->
                  s.content(CssContent.empty())
                      .absolute()
                      .insetBlockEnd(px(-1))
                      .insetInlineStart(zero())
                      .blockSize(px(2))
                      .inlineSize(pct(100))
                      .bg(Look.TRACE)
                      .on(
                          Media.MOTION_SAFE,
                          m ->
                              m.animation(
                                  Animation.of(
                                      HOLD,
                                      CssDuration.ms((int) Settings.WAIT.toMillis()),
                                      Easing.linear()))));
    }

    private static void trace(ScopeStyle scope) {
      scope
          .select(":scope .story h3", s -> s.fontSize(rem(1.375)))
          .select(":scope .story p", s -> s.mt(rem(0.25)).minBlockSize(lh(1)))
          .select(
              ":scope .waterfall",
              s ->
                  s.listStyleNone()
                      .mt(rem(1))
                      .bg(Look.PACKAGE)
                      .border(Border.solid(px(2), Look.PACKAGE_EDGE))
                      .py(rem(0.375)))
          .select(
              ":scope .waterfall button",
              s ->
                  s.grid()
                      .gridColumns(
                          TrackList.of(
                              GridTrack.minmax(zero(), GridTrack.fr(2)),
                              GridTrack.minmax(zero(), GridTrack.fr(3)),
                              rem(6.5)))
                      .itemsCenter()
                      .gap(rem(0.75))
                      .inlineSize(pct(100))
                      .textAlign(TextAlign.START)
                      .border(Border.none())
                      .py(rem(0.3125)))
          .select(
              ":scope .waterfall button[aria-current] :is(.service, .time)",
              s -> s.textColor(Look.SIGNAL_INK))
          .select(
              ":scope .label",
              s -> s.minInlineSize(zero()).flex().flexWrap().itemsBaseline().colGap(rem(0.5)))
          .select(
              ":scope .waterfall button[data-related] .extent:not(.failed)", s -> s.bg(Look.PAD))
          .select(
              ":scope .waterfall button[data-related] .service",
              s -> s.textColor(Tokens.TEXT_PRIMARY).fontWeight(600))
          .select(
              ":scope .plot button[data-preview]", s -> s.outline(Border.solid(px(2), Look.PAD)))
          .select(":scope .track", s -> s.relative().blockSize(px(12)))
          .select(
              ":scope .extent",
              s ->
                  s.absolute()
                      .insetBlockStart(zero())
                      .insetBlockEnd(zero())
                      .minInlineSize(px(3))
                      .bg(Look.TRACE))
          .select(":scope .extent.failed", s -> s.bg(Tokens.STATUS_DANGER))
          .select(":scope button[aria-current] .extent:not(.failed)", s -> s.bg(Look.SIGNAL_INK))
          .select(
              ":scope .head",
              s ->
                  s.flex()
                      .flexWrap()
                      .itemsCenter()
                      .justifyBetween()
                      .gap(rem(0.75))
                      .mt(rem(1.5))
                      .mb(rem(0.5)))
          .select(":scope h4", s -> s.fontSize(rem(1)))
          .select(":scope .tabs", s -> s.flex());
      for (var depth = 1; depth <= 6; depth++) {
        var indent = rem(0.875 * depth);
        scope.select(":scope .depth" + depth, s -> s.ps(indent));
      }
    }

    private static void tables(ScopeStyle scope) {
      scope
          .select(":scope .sideways", s -> s.styles(Look.sideways()))
          .select(
              ":scope table",
              s -> s.borderSeparateZero().inlineSize(pct(100)).fontSize(Tokens.FONT_SIZE_SM))
          .select(
              ":scope :is(th, td)",
              s ->
                  s.textAlign(TextAlign.START)
                      .py(rem(0.375))
                      .pe(rem(1))
                      .borderBlockEnd(Border.hairline(Tokens.BORDER_SUBTLE)))
          .select(
              ":scope thead th",
              s -> s.typography(Look.LABEL).fontSize(rem(0.8125)).textColor(Tokens.TEXT_MUTED))
          .select(":scope tbody th", s -> s.fontWeight(560))
          .select(":scope td", s -> s.tabularNums())
          .select(":scope .trace :is(th, td)", s -> s.overflowWrapAnywhere())
          .select(":scope td del", s -> s.textColor(Tokens.TEXT_MUTED))
          .select(
              ":scope .bytes",
              s ->
                  s.maxBlockSize(rem(26))
                      .overflowY(Overflow.AUTO)
                      .fontFamily(Tokens.FONT_MONO)
                      .fontStretch(76)
                      .mt(rem(0.5)))
          .select(":scope .bytes table", s -> s.fontSize(rem(0.75)))
          .select(":scope .bytes :is(th, td)", s -> s.py(rem(0.1875)).whiteSpace(WhiteSpace.NOWRAP))
          .select(":scope .bytes td:nth-child(-n + 2)", s -> s.textColor(Tokens.TEXT_MUTED));
    }
  }
}
