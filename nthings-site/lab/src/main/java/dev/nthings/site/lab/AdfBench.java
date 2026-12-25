package dev.nthings.site.lab;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.pct;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;
import static dev.nthings.tessera.css.CssLength.zero;

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.ast.AdfBlock;
import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.ast.AdfInline;
import dev.nthings.adf4j.ast.AdfNode;
import dev.nthings.adf4j.ast.DocContent;
import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.ParseResult;
import dev.nthings.site.design.Look;
import dev.nthings.tessera.components.CodeBlock;
import dev.nthings.tessera.core.AriaCurrent;
import dev.nthings.tessera.core.AriaLive;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.wasm.Events;
import dev.nthings.tessera.wasm.FetchResult;
import dev.nthings.tessera.wasm.Live;
import dev.nthings.tessera.wasm.LiveContent;
import dev.nthings.tessera.wasm.LiveContext;
import dev.nthings.tessera.wasm.LiveElement;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/// A document on the bench. Pressing a block shows its node in three forms: the ADF JSON it came
/// from, the Java that builds it and the Markdown it becomes. The page publishes the bench as plain
/// markup, and the same class takes over when it runs in the browser.
public final class AdfBench {
  /// What `start` in [#still(IntoElement)] turns into: the status, which takes over its focus.
  public static final ElementRef STATE = ElementRef.page("bench-state");

  private static final AdfToMarkdown MARKDOWN = AdfToMarkdown.create();
  private static final String FIRST = "/content/2";
  private static final String ENDPOINT = "/api/confluence-adf.json?url=";

  private String source = Samples.json(Samples.INCIDENT);
  private ParseResult parsed = AdfJson.parse(source);
  private final boolean opener;
  private double reading;
  private double writing;
  private String selected = FIRST;
  private boolean editing;
  private String address = "";
  private String notice = "";
  private String copied = "";
  private String form = "Markdown";
  private @Nullable LiveContext context;

  /// A bench that can also open a public Confluence page when `opener` is set.
  AdfBench(boolean opener) {
    this.opener = opener;
    measure();
  }

  /// The bench as plain markup, for the page as published. `start`, the control that brings it to
  /// life, sits where the running bench shows its status.
  public static IntoElement still(IntoElement start) {
    return new AdfBench(false).layout(Wiring.INERT, start);
  }

  LiveContent view(LiveContext live) {
    var root = live.root();
    if (context == null) {
      // On a phone the drawer opens over the document, so the bench moves up to make room for both.
      root.host().afterRender(() -> root.host().scrollIntoView(STATE));
    }
    context = live;
    return Live.compose(at ->
        layout(
            new Wiring() {
              @Override
              public IntoElement press(TagElement control, Runnable action) {
                return at.place(
                    LiveElement.of(control)
                        .on(
                            Events.CLICK,
                            event -> {
                              event.stopPropagation();
                              root.update(action).run();
                            }));
              }

              @Override
              public IntoElement edit(TagElement control, String value, Consumer<String> change) {
                return at.place(
                    LiveElement.of(control)
                        .bindValue(value)
                        .onValueChange(text -> root.update(() -> change.accept(text)).run()));
              }
            },
            div(strong("Java is running here"), span(status()))
                .id(STATE)
                .tabIndex(-1)
                .attr("class", "status")));
  }

  // --- State --------------------------------------------------------------------------------

  private void read(String json) {
    source = json;
    measure();
    var document = parsed.document();
    if (document != null && !selected.isEmpty() && document.nodeAt(selected) == null) {
      selected = "";
    }
  }

  private void measure() {
    var start = System.nanoTime();
    parsed = AdfJson.parse(source);
    var read = System.nanoTime();
    var document = parsed.document();
    if (document != null) {
      MARKDOWN.convert(document);
    }
    reading = (read - start) / 1e6;
    writing = (System.nanoTime() - read) / 1e6;
  }

  private void select(String pointer) {
    selected = pointer;
    copied = "";
  }

  /// Moves the selection by `step` in document order, through every node that can be pressed.
  private void step(int step) {
    var document = parsed.document();
    var live = context;
    if (document == null || live == null) {
      return;
    }
    var pointers = new ArrayList<String>();
    collect(document, "", pointers);
    var at = pointers.indexOf(selected);
    select(pointers.get(Math.clamp((long) at + step, 0, pointers.size() - 1)));
    var host = live.root().host();
    host.afterRender(() -> host.scrollIntoView(AdfSheet.SELECTED));
  }

  private static void collect(AdfNode parent, String pointer, List<String> pointers) {
    var content = parent.content();
    for (var i = 0; i < content.size(); i++) {
      if (!(content.get(i) instanceof AdfInline)) {
        var at = pointer + "/content/" + i;
        pointers.add(at);
        collect(content.get(i), at, pointers);
      }
    }
  }

  private void open() {
    var live = context;
    if (live == null || address.isBlank()) {
      return;
    }
    notice = "Loading the page\u2026";
    live.root()
        .host()
        .fetchText(
            ENDPOINT + URLEncoder.encode(address.strip(), StandardCharsets.UTF_8),
            result -> {
              switch (result) {
                case FetchResult.Ok(var body) -> show(body);
                case FetchResult.HttpError(_, var body) -> notice = field(body, "error");
                case FetchResult.NetworkError _ ->
                    notice = "The page could not be reached. Check the connection and try again.";
              }
            });
  }

  private void show(String body) {
    var json = field(body, "adfJson");
    if (json.isEmpty()) {
      notice = "That page has no ADF content.";
      return;
    }
    read(json);
    select("");
    editing = false;
    notice = "Showing \u201c" + field(body, "title") + "\u201d.";
  }

  private static String field(String json, String name) {
    try {
      return JsonMapper.shared().readTree(json).path(name).asString("");
    } catch (JacksonException _) {
      return "The site did not answer as expected. Try again later.";
    }
  }

  private void copy(String form, String text) {
    if (context != null) {
      context.root().host().copyText(text, () -> copied = form, reason -> notice = reason);
    }
  }

  // --- Markup -------------------------------------------------------------------------------

  private IntoElement layout(Wiring wiring, IntoElement state) {
    var document = parsed.document();
    var live = wiring != Wiring.INERT;
    var bar =
        div(
                div(
                        wiring.button(
                            choice("Document").ariaPressed(!editing), () -> editing = false),
                        wiring.button(
                            choice("ADF JSON").ariaPressed(editing), () -> editing = true))
                    .attr("class", "modes"),
                state)
            .attr("class", "bar");
    var wired = document != null && !editing && !selected.isEmpty();
    var content =
        div(
                section(sheet(document, wiring)).attr("class", "sheet").ariaLabel("Document"),
                wired ? wire() : empty(),
                section(forms(document, wiring)).attr("class", "forms").ariaLabel("Selected node"))
            .attr("class", "surface");
    return new Bench(
        div(bar, content, live && opener ? opener(wiring) : empty())
            .attr("class", live ? "live" : "still"));
  }

  /// The wire from the selected block to its forms. It climbs or falls, whichever has room. Another
  /// selection has its own wire, which lights up as it appears.
  private IntoElement wire() {
    return fragment()
        .children(
            Stream.of("lead climbing", "lead falling", "pad from", "pad to")
                .map(part ->
                    div().attr("class", "wire " + part).ariaHidden(true).key(part + selected)));
  }

  private static TagElement choice(String label) {
    return button(label).attr("type", "button");
  }

  private IntoElement sheet(@Nullable AdfDocument document, Wiring wiring) {
    if (editing) {
      var editor =
          wiring.edit(
              textarea().ariaLabel("ADF JSON").attr("spellcheck", "false"), source, this::read);
      return div(editor, problems());
    }
    return document == null
        ? problems()
        : new AdfSheet(selected, wiring, this::select).sheet(document);
  }

  private IntoElement problems() {
    var list = ul().attr("class", "problems").ariaLive(AriaLive.POLITE);
    for (var found : parsed.diagnostics()) {
      if (found.severity() != Diagnostic.Severity.INFO) {
        list.child(li(found.message() + (found.path().isEmpty() ? "" : " At " + found.path())));
      }
    }
    return list;
  }

  private IntoElement forms(@Nullable AdfDocument document, Wiring wiring) {
    if (document == null) {
      return p("This is not an ADF document yet. The problems are listed below the JSON.");
    }
    var found = selected.isEmpty() ? document : document.nodeAt(selected);
    var node = found == null ? document : found;
    var java = node instanceof AdfDocument whole ? JavaText.of(whole) : JavaText.of(node);
    return fragment(
        div(
                path(document, wiring),
                div(
                        wiring.button(choice("Previous"), () -> step(-1)),
                        wiring.button(choice("Next"), () -> step(1)))
                    .attr("class", "steps"))
            .attr("class", "node"),
        div(tab("Markdown", wiring), tab("Java", wiring), tab("ADF JSON", wiring))
            .attr("class", "tabs"),
        form("Markdown", "markdown", markdown(node), wiring),
        form("Java", "java", java, wiring),
        form("ADF JSON", "json", json(node), wiring));
  }

  private IntoElement tab(String title, Wiring wiring) {
    return wiring.button(choice(title).ariaPressed(form.equals(title)), () -> form = title);
  }

  private IntoElement form(String title, String language, String code, Wiring wiring) {
    var block = CodeBlock.of(code).language(language).plain().scopeId(language);
    return div(
            div(
                    h3(title),
                    wiring.button(
                        choice(copied.equals(title) ? "Copied" : "Copy")
                            .ariaLabel(copied.equals(title) ? title + " copied" : "Copy " + title),
                        () -> copy(title, code)))
                .attr("class", "head"),
            language.equals("markdown") ? block.wrapped() : block)
        .attr("class", form.equals(title) ? "form open" : "form");
  }

  /// The nodes from the document down to the selected one, each of which can be selected.
  private TagElement path(AdfDocument document, Wiring wiring) {
    var steps = new ArrayList<IntoElement>();
    steps.add(step("doc", "", wiring));
    // A pointer is a run of `/content/<index>`.
    var parts = selected.split("(?=/content/)");
    var pointer = "";
    for (var part : parts) {
      if (!part.isEmpty()) {
        pointer += part;
        var node = document.nodeAt(pointer);
        if (node != null) {
          steps.add(step(node.type(), pointer, wiring));
        }
      }
    }
    return ol().ariaLabel("Path to the selected node").children(steps);
  }

  private TagElement step(String type, String pointer, Wiring wiring) {
    var control = choice(type);
    if (pointer.equals(selected)) {
      control.ariaCurrent(AriaCurrent.TRUE);
    }
    return li(wiring.button(control, () -> select(pointer)));
  }

  private IntoElement opener(Wiring wiring) {
    return div(
            div(
                label("Public Confluence page").attr("for", "bench-address"),
                wiring.edit(
                    input(InputType.URL)
                        .id(ElementRef.page("bench-address"))
                        .attr("placeholder", "https://example.atlassian.net/wiki/spaces/\u2026"),
                    address,
                    value -> address = value),
                wiring.button(choice("Open"), this::open)),
            p(notice).attr("class", "notice").ariaLive(AriaLive.POLITE))
        .attr("class", "opener");
  }

  // --- Forms of a node ----------------------------------------------------------------------

  private static String json(AdfNode node) {
    if (node instanceof AdfDocument document) {
      return JsonText.format(AdfJson.write(document)).text();
    }
    if (!(node instanceof AdfBlock block)) {
      return node.type();
    }
    var whole = AdfJson.write(new AdfDocument(1, List.of(block)));
    var range = JsonText.of(whole).range("/content/0");
    return range == null
        ? whole
        : JsonText.format(whole.substring(range.start(), range.end())).text();
  }

  private static String markdown(AdfNode node) {
    return switch (node) {
      case AdfDocument whole -> MARKDOWN.convert(whole).body().strip();
      case AdfBlock block when node instanceof DocContent ->
          MARKDOWN.convert(new AdfDocument(1, List.of(block))).body().strip();
      default -> "Written as part of its parent. Select the node above it.";
    };
  }

  private String status() {
    var document = parsed.document();
    var nodes = document == null ? 0 : document.walk().count();
    return nodes + " nodes, read in " + millis(reading) + ", written in " + millis(writing);
  }

  private static String millis(double value) {
    return Math.round(value * 100) / 100.0 + " ms";
  }

  // --- Look ---------------------------------------------------------------------------------

  private record Bench(TagElement content) implements Scope {
    // The wire, in pixels: half its width, the size of a 45 degree bend, how much further the outer
    // edge of the bend runs, and how far from the panel the wire rises.
    private static final double HALF = 1.5;
    private static final double CUT = 14;
    private static final double SLANT = 0.62;
    private static final double GUTTER = 30;

    /// A new selection sends a signal through its wire.
    private static final Keyframes LIT =
        Keyframes.named("adf-lit").start(s -> s.bg(Look.SIGNAL)).end(s -> s.bg(Look.TRACE));

    private static final Container FRAME = Container.named("adf-bench", Container.Type.INLINE_SIZE);

    @Override
    public String scopeName() {
      return "adf-bench";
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
      var line = Border.solid(px(2), Look.PACKAGE_EDGE);
      scope
          .root(s -> s.container(FRAME))
          .select(
              ":scope button",
              s ->
                  s.styles(Look.label())
                      .px(rem(0.75))
                      .py(rem(0.4375))
                      .bg(CssColor.transparent())
                      .textColor(Tokens.TEXT_MUTED)
                      .border(Border.hairline(Tokens.BORDER_SUBTLE))
                      .cursor(Cursor.POINTER)
                      .on(State.HOVER, h -> h.textColor(Tokens.TEXT_PRIMARY)))
          .select(
              ":scope button[aria-current]",
              s -> s.bg(Look.SIGNAL).textColor(Look.SIGNAL_INK).borderColor(Look.SIGNAL))
          .select(
              ":scope .bar",
              s ->
                  s.relative()
                      .flex()
                      .flexWrap()
                      .itemsCenter()
                      .justifyBetween()
                      .gap(rem(1))
                      .minBlockSize(rem(4))
                      .pb(rem(1))
                      .mb(rem(1.5))
                      .borderBlockEnd(Border.solid(px(2), Look.RULE)))
          .select(":scope :is(.modes,.steps)", s -> s.flex())
          .select(
              ":scope button[aria-pressed=\"true\"]",
              s -> s.bg(Look.RULE).textColor(Tokens.SURFACE_CANVAS).borderColor(Look.RULE))
          .select(
              ":scope button:disabled",
              s -> s.textColor(Tokens.TEXT_MUTED).opacity(0.6).cursor(Cursor.DEFAULT))
          .select(
              ":scope button[aria-current]:disabled", s -> s.textColor(Look.SIGNAL_INK).opacity(1))
          .select(
              ":scope button[aria-pressed=\"true\"]:disabled",
              s -> s.textColor(Tokens.SURFACE_CANVAS).opacity(1))
          .select(
              ":scope .status",
              s ->
                  s.styles(Look.label())
                      .flex()
                      .flexWrap()
                      .itemsCenter()
                      .gap(rem(0.875))
                      .textColor(Tokens.TEXT_MUTED)
                      .tabularNums())
          .select(
              ":scope .status strong",
              s -> s.bg(Look.SIGNAL).textColor(Look.SIGNAL_INK).px(rem(0.75)).py(rem(0.4375)))
          .select(":scope .surface", s -> s.relative().flex().flexCol().gap(rem(1.5)))
          .select(":scope :is(.wire, .tabs)", s -> s.hidden())
          .select(
              ":scope .sheet",
              s ->
                  s.minInlineSize(zero())
                      .bg(Look.PACKAGE)
                      .border(line)
                      .p(CssLength.fluid(rem(1), CssLength.cqi(3), rem(2.25))))
          .select(
              ":scope textarea",
              s ->
                  s.block()
                      .inlineSize(pct(100))
                      .minBlockSize(rem(34))
                      .fontFamily(Tokens.FONT_MONO)
                      .fontSize(rem(0.8125))
                      .fontStretch(80)
                      .lineHeight(1.6)
                      .textColor(Tokens.TEXT_PRIMARY)
                      .bg(CssColor.transparent())
                      .border(Border.none())
                      .outline(Border.none())
                      .whiteSpace(WhiteSpace.PRE)
                      .resize(Resize.NONE))
          .select(
              ":scope .sheet:has(textarea:focus)",
              s -> s.outline(Border.solid(px(2), Look.SIGNAL_LINE)))
          .select(":scope .problems", s -> s.ps(rem(1.25)).textColor(Tokens.STATUS_DANGER_TEXT))
          .select(":scope .forms", s -> s.minInlineSize(zero()).grid().gap(rem(1.25)))
          .select(
              ":scope .node", s -> s.flex().flexWrap().itemsCenter().justifyBetween().gap(rem(0.5)))
          .select(":scope .node ol", s -> s.listStyleNone().flex().flexWrap())
          .select(":scope .head", s -> s.flex().itemsCenter().justifyBetween().mb(rem(0.375)))
          .select(":scope .head h3", s -> s.fontSize(rem(1)))
          .select(
              ":scope .form",
              s ->
                  s.minInlineSize(zero())
                      .customProperty(CustomProperty.named("space-5"), zero())
                      .customProperty(CustomProperty.named("font-size-sm"), rem(0.8125)))
          .select(
              ":scope .form > [data-scope]", s -> s.maxBlockSize(rem(18)).overflowY(Overflow.AUTO))
          .select(
              ":scope .opener",
              s ->
                  s.mt(rem(1.5)).pt(rem(1)).borderBlockStart(Border.hairline(Tokens.BORDER_SUBTLE)))
          .select(":scope .opener > div", s -> s.flex().flexWrap().itemsCenter().gap(rem(0.625)))
          .select(":scope .opener label", s -> s.styles(Look.label()))
          .select(
              ":scope .opener input",
              s ->
                  s.flexGrow(1)
                      .minInlineSize(rem(12))
                      .fontSize(rem(1))
                      .px(rem(0.75))
                      .py(rem(0.375))
                      .textColor(Tokens.TEXT_PRIMARY)
                      .bg(Look.PACKAGE)
                      .border(Border.hairline(Tokens.TEXT_MUTED)))
          .select(":scope .notice", s -> s.mt(rem(0.5)).minBlockSize(CssLength.lh(1)))
          .on(FRAME.atLeast(rem(58)), Bench::wide)
          .on(FRAME.below(rem(58)), Bench::narrow);
    }

    /// One above the other, the forms are a drawer at the end of the window while the document is
    /// in view, so that pressing a block shows what it changes.
    private static void narrow(ScopeStyle scope) {
      scope
          .select(":scope button", s -> s.minBlockSize(rem(2.75)))
          .select(
              ":scope.live .forms",
              s ->
                  s.sticky()
                      .insetBlockEnd(zero())
                      .zIndex(2)
                      .maxBlockSize(CssLength.dvh(45))
                      .overflowY(Overflow.AUTO)
                      .py(rem(0.75))
                      .gap(rem(0.75))
                      .bg(Tokens.SURFACE_CANVAS)
                      .borderBlockStart(Border.solid(px(2), Look.RULE)))
          .select(":scope.live .tabs", s -> s.flex())
          .select(":scope.live .form:not(.open), :scope.live .head h3", s -> s.hidden())
          // The only Copy button in view shares the row of the tabs.
          .select(":scope.live .form", s -> s.relative())
          .select(
              ":scope.live .head",
              s -> s.absolute().insetBlockStart(rem(-3.5)).insetInlineEnd(zero()).mb(zero()))
          .select(":scope.live .status", s -> s.scrollMarginBlockEnd(CssLength.dvh(70)))
          .select(":scope [data-selected]", s -> s.scrollMarginBlockEnd(CssLength.dvh(48)));
    }

    /// Side by side, a wire runs from the selected block to its forms.
    private static void wide(ScopeStyle scope) {
      // How far below its top the panel takes the wire, at the height of the path buttons.
      var pin = rem(1.0625);
      var top = CssLength.anchor(AdfSheet.FORMS, CssLength.AnchorSide.TOP);
      var picked = CssLength.anchor(AdfSheet.PICKED, CssLength.AnchorSide.CENTER);
      scope
          .select(
              ":scope .surface",
              s ->
                  s.grid()
                      .gridColumns(
                          TrackList.of(
                              GridTrack.minmax(zero(), GridTrack.fr(1)),
                              GridTrack.minmax(zero(), GridTrack.fr(1))))
                      .gap(rem(4))
                      .itemsStart())
          .select(
              ":scope .forms", s -> s.sticky().insetBlockStart(rem(5)).anchorName(AdfSheet.FORMS))
          .select(":scope .wire", s -> s.block())
          .select(
              ":scope .pad",
              s -> s.absolute().inlineSize(px(8)).blockSize(px(8)).bg(Look.PAD).pointerEventsNone())
          .select(
              ":scope .pad.from",
              s ->
                  s.insetInlineStart(
                          CssLength.anchor(AdfSheet.PICKED, CssLength.AnchorSide.RIGHT).plus(px(6)))
                      .insetBlockStart(picked.minus(px(3))))
          .select(
              ":scope .pad.to",
              s ->
                  s.insetInlineEnd(CssLength.anchor(AdfSheet.FORMS, CssLength.AnchorSide.LEFT))
                      .insetBlockStart(top.plus(pin).minus(px(2.5))))
          .select(
              ":scope .lead",
              s ->
                  s.absolute()
                      .insetInlineStart(
                          CssLength.anchor(AdfSheet.PICKED, CssLength.AnchorSide.RIGHT).plus(px(6)))
                      .insetInlineEnd(CssLength.anchor(AdfSheet.FORMS, CssLength.AnchorSide.LEFT))
                      .bg(Look.TRACE)
                      .pointerEventsNone()
                      .animation(Animation.of(LIT, CssDuration.ms(900), Easing.easeOut())))
          .select(
              ":scope .lead.climbing",
              s -> s.insetBlockStart(top.plus(pin)).insetBlockEnd(picked).clipPath(trace(true)))
          .select(
              ":scope .lead.falling",
              s -> s.insetBlockStart(picked).insetBlockEnd(top.minus(pin)).clipPath(trace(false)));
    }

    /// A wire across a box, level at both ends and bent at 45 degrees beside the panel. It climbs
    /// from the box's bottom left to its top right, or falls from the top left to the bottom right.
    private static CssShape trace(boolean climbing) {
      return CssShape.polygon(
          bend(climbing, true, null, 0.0),
          bend(climbing, true, -CUT + SLANT, 0.0),
          bend(climbing, true, HALF, CUT + HALF - SLANT),
          bend(climbing, false, HALF, CUT + HALF + SLANT),
          bend(climbing, false, CUT + SLANT, 2 * HALF),
          new CssShape.Point(pct(100), across(climbing, false, 2 * HALF)),
          new CssShape.Point(pct(100), across(climbing, false, 0)),
          bend(climbing, false, CUT - SLANT, 0.0),
          bend(climbing, false, -HALF, CUT + HALF - SLANT),
          bend(climbing, true, -HALF, CUT + HALF + SLANT),
          bend(climbing, true, -CUT - SLANT, 2 * HALF),
          bend(climbing, true, null, 2 * HALF));
    }

    /// A corner `x` past the middle of the gutter, or at the box's left without one, and `y` from
    /// the edge where the wire starts or ends.
    private static CssShape.Point bend(
        boolean climbing, boolean starting, @Nullable Double x, double y) {
      return new CssShape.Point(
          x == null ? zero() : pct(100).minus(px(GUTTER - x)), across(climbing, starting, y));
    }

    private static CssLength across(boolean climbing, boolean starting, double y) {
      return climbing == starting ? pct(100).minus(px(y)) : px(y);
    }
  }
}
