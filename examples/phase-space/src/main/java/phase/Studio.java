package phase;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.pct;

import module dev.nthings.tessera.browser;
import module java.base;

/// The canvas keeps the high frequency paint loop. Tessera reconciles the actual controls, live
/// readings and series paths only when they need a new sample.
public final class Studio {
  private static final ElementRef STAGE = ElementRef.scoped("stage");
  private static final ElementRef INFO = ElementRef.scoped("info");
  private static final String[] PALETTES = {"Aurora", "Solar", "Glacier", "Orchid", "Silver"};
  private static final double[] SPEEDS = {1, 1.5, 2, .25, .5};

  private static final int[][] RAMPS = {
    {0x17edff, 0x21adff, 0x6166fc, 0xc767ff, 0xff6778, 0xff9f49, 0xffda81},
    {0xff3849, 0xf9552e, 0xff9623, 0xfda449, 0xffce65, 0xff9f20, 0xf56731},
    {0x4361ff, 0x247aff, 0x19bdff, 0x2cfcf2, 0x6fffd8, 0x19dfa7, 0x16cdb1},
    {0x5963ff, 0x754fff, 0xb550ff, 0xf551e2, 0xff4496, 0xff85ac, 0xfba879},
    {0x8195b5, 0xa3bbe0, 0xc7d9ed, 0xf1f9ff, 0xbaddff, 0xc7d9ed, 0x8195b5}
  };
  private final Map<Flow, String> miniatures = new EnumMap<>(Flow.class);

  private record Reading(double x, double y, double z) {}

  private Flow flow = Flow.LORENZ;
  private double[] values = flow.new Solver().values;
  private RollingSeries<Reading> signal = new RollingSeries<>(180, 1, (_, recent) -> recent);
  private Reading probe = new Reading(0, 0, 0);
  private static final int PARTITIONS = 4;
  private int latest;
  private long lastPulse = -1;
  private boolean pulsePending;
  private boolean ready, failed;
  private BrowserRoot root;
  private BrowserServices services;
  private Simulation simulation;
  private ParticlePlot plot;
  private double yaw, pitch, zoom, lastChart;
  private static final int MAX_TAIL = Swarm.HISTORY - 1;
  private int tail = (int) Math.round(.84 * MAX_TAIL);
  private double recoil, initialRecoil;
  private int fps, frames;
  private double windowStart;
  private int palette, speed, pointer = -1;
  private double px, py;
  private boolean orbit, focusMode;

  Studio() {
    for (var f : Flow.values()) miniatures.put(f, miniature(f));
    home();
  }

  public static void main(String[] args) {
    BrowserEntry.start(
        args,
        Map.of(
            "phase",
            id -> {
              var studio = new Studio();
              return BrowserRoot.mount(id, context -> studio.view(context.root()));
            }));
  }

  private void sky(PlotBackdrop layer) {
    var colors = RAMPS[palette];
    double w = layer.width(), h = layer.height();
    layer.radial(.32 * w, .53 * h, .4 * w, colors[1], .085);
    layer.radial(.64 * w, .48 * h, .4 * w, colors[4], .085);
    for (double x = w / 2 % 32; x < w; x += 32) {
      for (double y = h / 2 % 32; y < h; y += 32) {
        layer.rectangle(Math.round(x), Math.round(y), 1.3, 1.3, 0xb2c8ec, .11);
      }
    }
    var stars = new Random(2026);
    for (int i = 0; i < w * h * .002; i++) {
      double x = w * stars.nextDouble(), y = h * stars.nextDouble();
      double r = Math.pow(stars.nextDouble(), 4);
      layer.rectangle(x, y, .45 + r, .45 + r, 0xb2c8ec, .07 + .32 * r);
    }
  }

  private void start(BrowserRoot mounted, BrowserServices owner) {
    root = mounted;
    services = owner;
    var field = owner.element(STAGE);
    plot = field.particles(Swarm.HISTORY);
    plot.background(0x080b12, this::sky);
    plot.colorAxis(30. / 32, 14. / 32, 5. / 32);
    plot.palette(RAMPS[palette]);
    var workers =
        owner.numericWorkers(
            "engine",
            PARTITIONS,
            failure -> {
              failed = true;
              simulation.pause();
            });
    simulation =
        field.simulate(
            SimulationClock.fixedStep(120).maxBatch(24),
            workers,
            this::controls,
            this::receive,
            this::draw);
    field.observeSize(_ -> paint());
    root.invalidate();
  }

  private boolean running() {
    return simulation != null && simulation.playing() && !failed;
  }

  private void paint() {
    if (simulation != null && !failed) simulation.requestFrame();
  }

  private static double now() {
    return System.nanoTime() / 1_000_000.;
  }

  private NumericFrame controls(SimulationClock.Batch batch) {
    var controls = new NumericFrame().put("pulse", pulsePending ? 1 : 0);
    if (batch.reset()) controls.put("system", flow.ordinal());
    controls.doubles("parameters").addAll(values);
    pulsePending = false;
    return controls;
  }

  private void receive(SimulationClock.Batch batch, List<NumericFrame> results) {
    var frames = new ParticleFrame[results.size()];
    for (int i = 0; i < frames.length; i++) {
      frames[i] =
          ParticleFrame.view(
              results.get(i).column("positions"), Swarm.COUNT, Swarm.RIBBONS, (batch.tick() & 1) != 0);
    }
    if (batch.reset()) plot.reset();
    plot.update(frames);
    var samples = results.getFirst().column("probe");
    for (int i = 0; i < samples.size(); i += 4) {
      latest = (int) samples.get(i);
      probe = new Reading(samples.get(i + 1), samples.get(i + 2), samples.get(i + 3));
      signal.add(latest, probe);
    }
    if (!ready || samples.size() > 0 && (!running() || now() - lastChart >= 110)) {
      ready = true;
      lastChart = now();
      root.invalidate();
    }
    if (lastPulse >= 0 && !simulation.reducedMotion()) {
      double age = batch.tick() - lastPulse;
      double peak = .69 * flow.impulse();
      recoil =
          age < Flow.PULSE_TICKS
              ? initialRecoil
                  + (peak - initialRecoil) * .5 * (1 - Math.cos(Math.PI * age / Flow.PULSE_TICKS))
              : peak * Math.exp(-.022 * (age - Flow.PULSE_TICKS));
    }
  }

  private void draw(double elapsed) {
    if (simulation.reducedMotion() && !running()) {
      orbit = false;
      recoil = 0;
    }
    if (orbit && pointer == -1) yaw += elapsed * .19;
    double now = now();
    boolean painted =
        ready && plot.draw(new ParticlePlot.Camera(yaw, pitch, -.13, zoom / (1 + recoil)), tail);
    // A new batch or a camera move counts as one painted frame. Repeated
    // display callbacks with identical data and camera don't count.
    if (painted && running()) {
      if (windowStart == 0 || now - windowStart > 2500) {
        windowStart = now;
        frames = 0;
      } else {
        frames++;
        if (now - windowStart >= 1000) {
          fps = (int) Math.round(frames * 1000 / (now - windowStart));
          frames = 0;
          windowStart = now;
        }
      }
    }
  }

  private void home() {
    yaw = flow.yaw;
    pitch = flow.pitch;
    zoom = 1;
    orbit = false;
    paint();
  }

  private void load(Flow f) {
    flow = f;
    values = f.new Solver().values;
    signal = new RollingSeries<>(180, 1, (_, recent) -> recent);
    probe = new Reading(0, 0, 0);
    ready = false;
    windowStart = 0;
    fps = 0;
    lastPulse = -1;
    pulsePending = false;
    latest = 0;
    recoil = initialRecoil = 0;
    simulation.reset();
    home();
  }

  private void toggle() {
    if (failed) return;
    if (running()) simulation.pause();
    else simulation.play();
    windowStart = 0;
    fps = 0;
    paint();
  }

  private void magnify(double factor) {
    zoom = Math.clamp(zoom * factor, .38, 4);
    paint();
  }

  private void rotate(double horizontal, double vertical) {
    yaw += horizontal;
    pitch = Math.clamp(pitch + vertical, -1.57, 1.57);
    orbit = false;
    paint();
  }

  private void keys(KeyboardEvent event) {
    switch (event.key()) {
      case "ArrowLeft" -> rotate(-.12, 0);
      case "ArrowRight" -> rotate(.12, 0);
      case "ArrowUp" -> rotate(0, .12);
      case "ArrowDown" -> rotate(0, -.12);
      case "+", "=" -> magnify(1.15);
      case "-" -> magnify(1 / 1.15);
      case "0" -> home();
      case "." -> {
        if (!failed) simulation.step();
      }
      case " " -> {
        if (!event.repeat()) toggle();
      }
      default -> {
        return;
      }
    }
    event.preventDefault();
    root.invalidate();
  }

  private Content field() {
    var field =
        canvas()
            .id(STAGE)
            .tabIndex(0)
            .role(Role.IMG)
            .ariaLabel(
                flow.label
                    + " attractor. Arrow keys rotate, plus and minus zoom, zero resets the view,"
                    + " space toggles motion, period steps forward.");
    return LiveElement.of(field)
        .on(
            Events.POINTERDOWN,
            e -> {
              if (!e.isPrimary() || e.button() != 0) return;
              pointer = e.pointerId();
              px = e.clientX();
              py = e.clientY();
              services.element(STAGE).capturePointer(pointer);
            })
        .on(
            Events.POINTERMOVE,
            e -> {
              if (pointer != e.pointerId()) return;
              rotate((e.clientX() - px) * .007, (py - e.clientY()) * .007);
              px = e.clientX();
              py = e.clientY();
            })
        .on(
            Events.LOSTPOINTERCAPTURE,
            e -> {
              if (e.pointerId() == pointer) {
                pointer = -1;
                root.invalidate();
              }
            })
        .on(
            Events.WHEEL,
            e -> {
              if (e.ctrlKey() || e.metaKey()) return;
              e.preventDefault();
              double pixels = e.deltaY() * (e.deltaMode() == WheelEvent.Unit.PIXEL ? 1 : 18);
              magnify(Math.exp(Math.clamp(-pixels * .0016, -.3, .3)));
            })
        .on(
            Events.DBLCLICK,
            _ -> {
              home();
              root.invalidate();
            })
        .on(Events.KEYDOWN, this::keys);
  }

  private static TagElement icon(String path) {
    return Icon.stroked(20, 24, 1.6, Icon.path(path));
  }

  private static TagElement action(String name, String path, Runnable handler) {
    return button(icon(path)).attr("class", "icon").title(name).ariaLabel(name).onClick(handler);
  }

  private Content top() {
    return header(
        div(brand(), strong("Phase Space"), span("Tessera")).attr("class", "brand"),
        div(
                span(
                        span().ariaHidden(true),
                        text(failed ? "Unavailable" : running() ? "Live" : "Paused"),
                        small(fps > 0 && running() ? fps + " FPS" : "").attr("class", "fps"))
                    .attr("class", running() ? "state" : "state paused"),
                action(
                    "How it works",
                    "M22 12a10 10 0 1 1-20 0 10 10 0 1 1 20 0M12 11v5m0-9v.4",
                    () -> services.element(INFO).showModal()),
                button(
                        icon(
                            "M3 6.5h4L9 4h6l2 2.5h4a1 1 0 0 1 1 1V19a1 1 0 0 1-1 1H3a1 1 0 0"
                                + " 1-1-1V7.5a1 1 0 0 1 1-1M16 13a4 4 0 1 1-8 0 4 4 0 1 1 8 0"),
                        span("Capture"))
                    .ariaLabel("Capture PNG")
                    .title("Save the current view as PNG")
                    .attr("class", "save")
                    .onClick(() -> { if (ready) plot.savePng(flow.label + ".png"); }))
            .attr("class", "tools"));
  }

  private static TagElement brand() {
    var logo = Icon.svg(40, 40);
    for (int i = 0; i < 6; i++)
      logo.child(
          Icon.ellipse(20, 20, 17, 6.5)
              .attr("transform", "rotate(" + (i * 24 - 48) + " 20 20)")
              .attr("opacity", "0." + (i + 4)));
    return logo.attr("fill", "none").attr("stroke", "currentColor").attr("stroke-width", "1.65");
  }

  private String rate() {
    double v = SPEEDS[speed];
    return (v == (int) v ? Integer.toString((int) v) : Double.toString(v)) + "×";
  }

  private Content transport() {
    return div(
            action(
                    running() ? "Pause" : "Play",
                    running() ? "M8 6v12m8-12v12" : "M8 5l11 7-11 7Z",
                    this::toggle)
                .attr("class", running() ? "play" : "play stopped"),
            button(rate())
                .attr("class", "speed")
                .title("Cycle speed")
                .ariaLabel("Playback speed " + rate())
                .onClick(() -> {
                  speed = (speed + 1) % SPEEDS.length;
                  simulation.speed(SPEEDS[speed]);
                }),
            button(icon("M3 12a9 5 0 1 0 5-4.5M3 6v6h5M12 10v4"), span("Orbit"))
                .ariaLabel("Orbit")
                .attr("class", "orbit")
                .ariaPressed(orbit)
                .title("Automatic camera rotation")
                .onClick(() -> {
                  orbit = !orbit;
                  if (orbit && !running()) toggle();
                }),
            button(icon("M14 2 4 14h7l-1 8 10-12h-7z"), span("Pulse"))
                .attr("class", "pulse")
                .ariaLabel("Pulse")
                .title("Disturb the trajectories")
                .onClick(() -> {
                  lastPulse = simulation.tick();
                  initialRecoil = recoil;
                  pulsePending = true;
                  if (!running()) toggle();
                }))
        .attr("class", "transport");
  }

  private Content stage() {
    return div(
            field(),
            div(
                    h1(flow.label),
                    span(
                        failed
                            ? "Worker unavailable"
                            : ready ? "8,192 particles  ·  4 threads" : "Starting workers…"))
                .attr("class", "name"),
            action(
                    focusMode ? "Exit focus mode" : "Focus mode",
                    focusMode
                        ? "M9 3v6H3m18 0h-6V3M3 15h6v6m6 0v-6h6"
                        : "M9 3H3v6m18 0V3h-6M3 15v6h6m6 0h6v-6",
                    () -> {
                      focusMode = !focusMode;
                      paint();
                    })
                .attr("class", "expand icon"),
            div(
                    action("Zoom out", "M5 12h14", () -> magnify(1 / 1.2)),
                    action("Reset view", "M4 10a8 8 0 1 1 1.1 6M4 4v6h6", this::home),
                    action("Zoom in", "M5 12h14M12 5v14", () -> magnify(1.2)))
                .attr("class", "zoom"),
            transport(),
            span(icon("M5 11a7 7 0 1 1 14 0v3a7 7 0 1 1-14 0zM12 4v6"), text("Drag to rotate"))
                .attr("class", "hint"))
        .attr("class", "stage");
  }

  private Content dock() {
    var row = div().attr("class", "dock").role(Role.GROUP).ariaLabel("Attractor");
    for (var f : Flow.values()) {
      var drawing = Icon.svg(100, 78).child(Icon.path(miniatures.get(f)));
      row.child(button(drawing, span(f.label)).ariaPressed(f == flow).onClick(() -> load(f)));
    }
    return row;
  }

  private static String miniature(Flow f) {
    var solver = f.new Solver();
    var v = new Flow.Vector();
    v.set(.85, .32, .9);
    for (int k = 0; k < 1200; k++) solver.step(v, f.dt);
    var out = new StringBuilder();
    for (int k = 0; k < 800; k++) {
      if (f == Flow.LORENZ && k == 400) v.set(-v.x, -v.y, v.z);
      for (int step = 0; step < 6; step++) solver.step(v, f.dt);
      double x = Math.cos(f.yaw) * v.x + Math.sin(f.yaw) * v.y;
      double y = Math.cos(f.yaw) * v.y - Math.sin(f.yaw) * v.x;
      double h = Math.cos(f.pitch) * (v.z - f.center) - Math.sin(f.pitch) * y;
      double scale = (f == Flow.LORENZ ? 39 : 31) / f.radius;

      out.append(k == 0 || (f == Flow.LORENZ && k == 400) ? 'M' : 'L')
          .append(Math.round(50 + scale * x))
          .append(' ')
          .append(Math.round(39 - scale * h));
    }
    return out.toString();
  }

  private static String decimal(double x) {
    long n = Math.round(Math.abs(x) * 100);
    return (x < 0 ? "−" : "") + (n / 100) + "." + (n % 100 < 10 ? "0" : "") + (n % 100);
  }

  private static TagElement track(TagElement slider, double fraction) {
    return span(span().ariaHidden(true).live(s -> s.inlineSize(pct(100 * fraction))), slider)
        .attr("class", "track");
  }

  private Content control(int index) {
    var d = flow.dials[index];
    double v = values[index];
    return label(
        span(strong(d.symbol()), text(d.name()), small(decimal(v))).attr("class", "caption"),
        track(
            input(InputType.RANGE)
                .ariaLabel(d.name())
                .attr("min", "" + d.min())
                .attr("max", "" + d.max())
                .attr("step", ".01")
                .bindValue(
                    "" + v,
                    text -> values[index] = Double.parseDouble(text)),
            (v - d.min()) / (d.max() - d.min())));
  }

  private Content panel() {
    var colors = div().role(Role.GROUP).ariaLabel("Color palette").attr("class", "palettes");
    for (int i = 0; i < PALETTES.length; i++) {
      int id = i;
      String name = PALETTES[i];
      colors.child(
          button()
              .title(name)
              .ariaLabel(name)
              .ariaPressed(i == palette)
              .onClick(() -> {
                palette = id;
                plot.palette(RAMPS[id]);
                paint();
              }));
    }
    var percentage = Math.round(100. * tail / MAX_TAIL) + "%";
    return aside(
            section(
                    div(
                            h2("Parameters"),
                            action(
                                "Reset parameters",
                                "M3 10a9 9 0 1 1 1 7M3 4v6h6",
                                () -> load(flow)))
                        .attr("class", "row"),
                    control(0),
                    control(1),
                    control(2))
                .attr("class", "controls"),
            section(
                h2("Appearance"),
                div(span("Palette"), colors).attr("class", "palette"),
                label(
                    span(text("Trail length"), small(percentage)).attr("class", "caption"),
                    track(
                        input(InputType.RANGE)
                            .attr("min", "0")
                            .attr("max", "" + MAX_TAIL)
                            .ariaLabel("Trail length")
                            .ariaValueText(percentage)
                            .bindValue(
                                "" + tail,
                                t -> {
                                  tail = Integer.parseInt(t);
                                  paint();
                                }),
                        (double) tail / MAX_TAIL))),
            signal())
        .ariaLabel("Simulation controls");
  }

  private Content signal() {
    var data = signal.snapshot(latest);
    var f = flow;
    double lo = -f.radius * 1.2, hi = f.center + f.radius * 1.25;
    var plot = new SeriesPlot<>(data, new LinearScale(lo, hi), 300, 110);
    var graph =
        Icon.svg(300, 110)
            .attr("preserveAspectRatio", "none")
            .ariaHidden(false)
            .role(Role.IMG)
            .ariaLabel("Recent x, y and z coordinates of the first particle")
            .children(plot.line(Reading::x), plot.line(Reading::y), plot.line(Reading::z));
    long mark = lastPulse / 8;
    if (lastPulse >= 0 && plot.window().contains(mark))
      graph.child(plot.rule(mark).attr("class", "event"));
    var v = probe;
    return section(
            div(h2("Trajectory"), span(icon("M2 12h5l3-8 4 16 3-8h5"))).attr("class", "row"),
            div(graph).attr("class", "scope"),
            div(span("X " + decimal(v.x)), span("Y " + decimal(v.y)), span("Z " + decimal(v.z)))
                .attr("class", "readings"))
        .attr("class", "signal");
  }

  private Content info() {
    var f = flow;
    return dialog(
            div(
                    h2("Inside " + f.label),
                    action("Close", "M5 5l14 14M5 19 19 5", () -> services.element(INFO).close()))
                .attr("class", "row"),
            p(
                "Four Java threads run in independent WebAssembly workers. Each evolves"
                    + " 2,048 particles under three coupled differential equations. The bright"
                    + " strands trace continuous paths. Nearby particles are reseeded around them"
                    + " to show how small differences grow."),
            div(
                    code("dx/dt = " + f.equations[0]),
                    code("dy/dt = " + f.equations[1]),
                    code("dz/dt = " + f.equations[2]))
                .attr("class", "math"),
            p(
                "256 particles leave trails. The chart follows one of them over the last 12 seconds"
                    + " at normal speed. Pulse applies a brief outward force and marks the chart."
                    + " Change a parameter to bend future paths. Reset parameters to reseed the"
                    + " system."),
            p(
                "Drag to rotate. Scroll to zoom. With the field focused, use the arrow keys, + and"
                    + " −, 0 to reset the view, Space to pause and period to advance one step."),
            small("Java 25 · Runge–Kutta 4 · Tessera · WebAssembly"))
        .id(INFO)
        .ariaLabel("How it works");
  }

  private Content view(BrowserRoot mounted) {
    return LiveElement.of(
            div(
                    top(),
                    Elements.main(div(stage(), dock()).attr("class", "workspace"), panel()),
                    info(),
                    Live.effect("simulation", owner -> start(mounted, owner)))
                .attr("class", focusMode ? "studio focus" : "studio"))
        .on(
            Events.KEYDOWN,
            e -> {
              if (e.key().equals("Escape") && focusMode && !services.element(INFO).isOpen()) {
                focusMode = false;
                root.invalidate();
              }
            });
  }
}
