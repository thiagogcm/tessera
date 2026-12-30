package dev.nthings.site.lab.search;

import static dev.nthings.site.lab.BenchFrame.choice;
import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.pct;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;
import static dev.nthings.tessera.css.CssLength.zero;

import dev.nthings.site.design.Look;
import dev.nthings.site.lab.BenchFrame;
import dev.nthings.site.lab.search.Answer.Finding;
import dev.nthings.site.lab.search.Answer.Hit;
import dev.nthings.site.lab.search.Answer.Piece;
import dev.nthings.site.lab.search.Answer.Reason;
import dev.nthings.site.lab.search.Answer.Stem;
import dev.nthings.tessera.browser.BrowserServices;
import dev.nthings.tessera.browser.FetchResult;
import dev.nthings.tessera.browser.Live;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.LiveContext;
import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.browser.SharedView;
import dev.nthings.tessera.browser.SharedView.Controls;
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
import dev.nthings.tessera.document.Documents;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// A search of the site that shows its work: what it looks for instead of the words as typed, and
/// what each of them adds to the score of a result. The page publishes the answer to one query as
/// plain markup, and the same class answers the others when it runs in the browser.
public final class SearchBench {
  /// The name of the view of the browser image.
  public static final String VIEW = "search";

  /// Where the page finds the index.
  public static final String INDEX = "/search/index.bin";

  /// Queries that show a word with other endings, a mistake, a Java name and a question.
  private static final List<String> SAMPLES =
      List.of("sampled traces", "telemtry gateway", "SpanExporter", "how do I retry");

  private static final ElementRef QUERY = ElementRef.page("lucene-query");

  /// How many more results each press shows.
  private static final int STEP = 10;

  /// The most different words of a query that light up on their own.
  private static final int CHANNELS = 8;

  private record Result(Entry entry, float score, Finding finding) {}

  private @Nullable SearchIndex index;
  private BrowserServices.@Nullable Latest loading;
  private BrowserServices.@Nullable Latest scoring;
  private String problem = "";
  private double opening;
  private double answering;

  private String query = SAMPLES.getFirst();
  private Entry.@Nullable Kind kind;
  private int limit = STEP;
  private Answer answer = Answer.NONE;
  private List<Result> results = List.of();
  private double maxReasonPoints = 1;

  /// A bench that loads its index when it is first shown, unless it has one.
  SearchBench(@Nullable SearchIndex index) {
    this.index = index;
    ask(query);
  }

  /// The bench as plain markup, for the page as published. `start`, the control that brings it to
  /// life, sits where the running bench shows its status.
  public static IntoElement still(SearchIndex index, IntoElement start) {
    return new SearchBench(index).panel(start).fallback();
  }

  private SharedView panel(@Nullable IntoElement start) {
    return controls -> layout(controls, start == null ? BenchFrame.status(status()) : start);
  }

  LiveContent view(LiveContext live) {
    return Live.fragment(
        panel(null).live(),
        Live.effect(
            "search",
            services -> {
              loading = services.latest();
              scoring = services.latest();
              services.onDispose(() -> {
                loading = null;
                scoring = null;
              });
              if (services.focused(BenchFrame.STATE) || services.focused(QUERY)) {
                services.focus(QUERY);
                services.selectAll(QUERY);
              }
              load();
            }));
  }

  private void load() {
    var pending = loading;
    if (pending == null) return;
    problem = "";
    pending.replace(host ->
        host.fetchBytes(
            INDEX,
            result -> {
              if (result instanceof FetchResult.Ok(var file)) {
                var start = System.nanoTime();
                try {
                  index = SearchIndex.read(file);
                } catch (RuntimeException invalid) {
                  problem = "The search index could not be opened.";
                  return;
                }
                opening = (System.nanoTime() - start) / 1e6;
                ask(query);
              } else {
                problem = "The search index could not be loaded.";
              }
            }));
  }

  private void edit(String text) {
    query = text;
    var work = scoring;
    if (work != null && index != null) work.replace(host -> host.frame(() -> ask(query)));
  }

  private void ask(String text) {
    if (scoring != null) scoring.cancel();
    query = text;
    if (index == null) {
      return;
    }
    var start = System.nanoTime();
    answer = index.ask(text);
    if (answer.hits().stream().noneMatch(hit -> hit.entry().kind() == kind)) {
      kind = null;
    }
    show(STEP);
    answering = (System.nanoTime() - start) / 1e6;
  }

  private void choose(Entry.@Nullable Kind kind) {
    this.kind = kind;
    show(STEP);
  }

  private void show(int limit) {
    this.limit = limit;
    var opened = index;
    results =
        opened == null
            ? List.of()
            : chosen().stream()
                .limit(limit)
                .map(hit -> new Result(hit.entry(), hit.score(), opened.explain(answer, hit)))
                .toList();
    maxReasonPoints =
        results.stream()
            .flatMap(result -> result.finding().reasons().stream())
            .mapToDouble(Reason::points)
            .max()
            .orElse(1);
  }

  private List<Hit> chosen() {
    return kind == null
        ? answer.hits()
        : answer.hits().stream().filter(hit -> hit.entry().kind() == kind).toList();
  }

  // --- Markup -------------------------------------------------------------------------------

  private IntoElement layout(Controls wiring, IntoElement state) {
    // Pressing the published field brings the bench to life too, and the real one takes its focus.
    var field =
        wiring.bind(
            () -> Documents.wasmStart(query).ariaLabel("Search this site: " + query).id(QUERY),
            _ ->
                LiveElement.of(
                        input(InputType.SEARCH)
                            .attr("maxlength", "100")
                            .attr("autocomplete", "off")
                            .attr("spellcheck", "false")
                            .ariaLabel("Search this site")
                            .id(QUERY))
                    .bindValue(query)
                    .onValueChange(this::edit));
    var bar =
        div(div(p("Search this site"), field).attr("class", "field"), state).attr("class", "bar");
    var samples = div(span("Try")).attr("class", "samples");
    for (var sample : SAMPLES) {
      samples.child(
          wiring.button(
              choice(sample).onlyIf(sample.equals(query), c -> c.ariaCurrent(AriaCurrent.TRUE)),
              () -> ask(sample)));
    }
    if (!problem.isEmpty()) {
      samples.child(
          wiring.bind(
              () -> empty(),
              root ->
                  LiveElement.of(choice("Retry search"))
                      .onClick(
                          root.update(() -> {
                            root.services().focus(QUERY);
                            load();
                          }))));
    }
    var chosen = chosen().size();
    return new Bench(
        div(
            bar,
            samples,
            answer.words().isEmpty() ? empty() : path(),
            div(h2(count()).ariaLive(AriaLive.POLITE), kinds(wiring)).attr("class", "head"),
            ol().attr("class", "results").children(results.stream().map(this::result).toList()),
            chosen > limit
                ? wiring.button(
                    choice("Show " + Math.min(STEP, chosen - limit) + " more")
                        .attr("class", "more"),
                    () -> show(limit + STEP))
                : empty()));
  }

  private String status() {
    return index == null
        ? problem.isEmpty() ? "Opening the index\u2026" : problem
        : index.size()
            + " entries, opened in "
            + millis(opening)
            + ", answered in "
            + millis(answering);
  }

  private static String millis(double value) {
    return (value < 10 ? "" + Math.round(value * 10) / 10.0 : "" + Math.round(value)) + " ms";
  }

  /// How the words as typed became what the index has.
  private IntoElement path() {
    var rows = new ArrayList<IntoElement>();
    var common = new ArrayList<String>();
    for (var word : answer.words()) {
      var stems = word.stems();
      if (stems.isEmpty()) {
        common.add(word.typed());
      }
      for (var i = 0; i < stems.size(); i++) {
        var stem = stems.get(i);
        var row = tr();
        if (i == 0) {
          row.child(typed(word.typed()).attr("rowspan", "" + stems.size()));
        }
        // A Java name is one wire that splits up.
        if (stems.size() > 1) {
          row.attr("class", i == 0 ? "fork first" : i == stems.size() - 1 ? "fork last" : "fork");
        }
        var number = answer.stems().indexOf(stem);
        rows.add(
            row.children(
                    td(run(code(stem.term()).attr("class", "chip"))).attr("class", "stem"),
                    td(run(found(stem, number))))
                .onlyIf(number >= 0, r -> r.attr("data-stem", "" + number))
                .key(rows.size() + stem.term()));
      }
    }
    if (!common.isEmpty()) {
      var note = span("too common to look for").attr("class", "note");
      rows.add(
          tr(typed(String.join(" ", common)), td(run(note)).attr("colspan", "2")).key("common"));
    }
    return table(
            thead(
                tr(
                    BenchFrame.column("You type"),
                    BenchFrame.column("Lucene looks for"),
                    BenchFrame.column("The site has"))),
            tbody().children(rows))
        .attr("class", "path");
  }

  private static TagElement typed(String text) {
    // A long Java name can break between its words, at an invisible space.
    var name = text.replaceAll("(?<=[a-z])(?=[A-Z])", "\u200b");
    return td(span(name).attr("class", "chip")).attr("class", "typed");
  }

  /// The end of a wire.
  private static IntoElement run(IntoElement end) {
    return div(end).attr("class", "run");
  }

  /// How the results in view spell `stem`.
  private IntoElement found(Stem stem, int number) {
    if (number < 0) {
      return span("nothing like it").attr("class", "note");
    }
    var forms =
        results.stream()
            .flatMap(result -> result.finding().reasons().stream())
            .filter(reason -> reason.stem() == number)
            .flatMap(reason -> reason.forms().stream())
            .distinct()
            .limit(4)
            .toList();
    return span(
            stem.isClose() ? span("spelled almost like it: ").attr("class", "note") : empty(),
            text(String.join(", ", forms)))
        .attr("class", "forms");
  }

  private String count() {
    var hits = answer.hits().size();
    if (index == null) {
      return problem.isEmpty() ? "Opening the index\u2026" : "No index";
    }
    if (answer.words().isEmpty()) {
      return "Type a word to search " + index.size() + " sections and types";
    }
    if (hits == 0) {
      return "Nothing on this site matches";
    }
    var stems = answer.stems().size();
    return hits
        + (hits == 1 ? " result" : " results")
        + (!answer.complete()
            ? " with some of the words"
            : stems == 1 ? "" : stems == 2 ? " with both words" : " with all words");
  }

  /// A button for each kind among the results, unless there is only one.
  private IntoElement kinds(Controls wiring) {
    var kinds = answer.hits().stream().map(hit -> hit.entry().kind()).distinct().sorted().toList();
    if (kinds.size() < 2) {
      return empty();
    }
    var buttons = div().attr("class", "kinds");
    buttons.child(kind(wiring, null, "All", answer.hits().size()));
    for (var each : kinds) {
      var hits = answer.hits().stream().filter(hit -> hit.entry().kind() == each).count();
      buttons.child(kind(wiring, each, each.many(), hits));
    }
    return buttons;
  }

  private IntoElement kind(Controls wiring, Entry.@Nullable Kind kind, String label, long hits) {
    return wiring.button(
        choice(label + " " + hits).ariaPressed(this.kind == kind), () -> choose(kind));
  }

  private IntoElement result(Result result) {
    var entry = result.entry();
    var finding = result.finding();
    return li(
            div(
                    p(entry.kind().one() + ", " + entry.place()).attr("class", "place"),
                    h3(a(entry.url(), marked(finding.title()))),
                    p(marked(finding.text())).attr("class", "text"))
                .attr("class", "found"),
            div(
                    p(strong(points(result.score())), text(" points")).attr("class", "score"),
                    ul().ariaLabel("Why it is here")
                        .children(finding.reasons().stream().map(this::reason).toList()))
                .attr("class", "why"))
        .key(entry.url());
  }

  private static IntoElement marked(List<Piece> pieces) {
    return fragment()
        .children(
            pieces.stream()
                .map(piece ->
                    piece.stem() < 0
                        ? text(piece.text())
                        : mark(piece.text()).attr("data-stem", "" + piece.stem())));
  }

  private IntoElement reason(Reason reason) {
    var width = pct(100 * reason.points() / maxReasonPoints);
    var place = reason.isInTitle() ? "in the title" : "in the text";
    return li(
            span(
                span(String.join(", ", reason.forms().stream().limit(3).toList()))
                    .attr("class", "forms"),
                span(" " + (reason.times() == 1 ? place : place + ", " + reason.times() + " times"))
                    .attr("class", "note")),
            span(points(reason.points())).attr("class", "points"),
            span(span().attr("class", "extent").live(s -> s.inlineSize(width)))
                .attr("class", "track")
                .ariaHidden(true))
        .attr("data-stem", "" + reason.stem());
  }

  private static String points(float value) {
    return "" + Math.round(value * 10) / 10.0;
  }

  // --- Look ---------------------------------------------------------------------------------

  private record Bench(TagElement content) implements Scope {
    private static final Container FRAME =
        Container.named("search-bench", Container.Type.INLINE_SIZE);

    /// A signal runs through the wires of a word that is new.
    private static final Keyframes LIT =
        Keyframes.named("search-lit").start(s -> s.bg(Look.SIGNAL)).end(s -> s.bg(Look.TRACE));

    @Override
    public String scopeName() {
      return "search-bench";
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
      asking(scope);
      path(scope);
      results(scope);
    }

    private static void asking(ScopeStyle scope) {
      scope
          .root(s -> s.container(FRAME))
          .select(":scope .bar", s -> s.itemsEnd())
          .select(
              ":scope .field", s -> s.flexGrow(1).minInlineSize(CssLength.min(rem(16), pct(100))))
          .select(
              ":scope .field p",
              s -> s.block().mb(rem(0.375)).typography(Look.LABEL).textColor(Tokens.TEXT_MUTED))
          .select(
              ":scope .field :is(input, button)",
              s ->
                  s.block()
                      .px(zero())
                      .inlineSize(pct(100))
                      .py(rem(0.25))
                      .textAlign(TextAlign.START)
                      .cursor(Cursor.TEXT)
                      .fontSize(CssLength.fluid(rem(1.5), CssLength.cqi(4), rem(2.5)))
                      .fontWeight(680)
                      .fontStretch(110)
                      .letterSpacing(CssLength.em(-0.02))
                      .textColor(Tokens.TEXT_PRIMARY)
                      .bg(CssColor.transparent())
                      .border(Border.none()))
          .select(":scope .samples", s -> s.flex().flexWrap().itemsCenter().gap(rem(0.5)))
          .select(
              ":scope .samples > span",
              s -> s.typography(Look.LABEL).textColor(Tokens.TEXT_MUTED).me(rem(0.25)));
    }

    /// Each word is a wire from what is typed to what the site has.
    private static void path(ScopeStyle scope) {
      scope
          .select(":scope .path", s -> s.mt(rem(2)).borderSeparateZero().maxInlineSize(pct(100)))
          .select(
              ":scope .path th",
              s ->
                  s.typography(Look.LABEL)
                      .fontSize(Tokens.FONT_SIZE_XS)
                      .textColor(Tokens.TEXT_MUTED)
                      .textAlign(TextAlign.START)
                      .pb(rem(0.375)))
          .select(
              ":scope .path td",
              s -> s.relative().p(zero()).blockSize(rem(2.75)).verticalAlign(VerticalAlign.MIDDLE))
          .select(
              ":scope .chip",
              s ->
                  s.relative()
                      .zIndex(1)
                      .inlineBlock()
                      .verticalAlign(VerticalAlign.MIDDLE)
                      .maxInlineSize(rem(16))
                      .overflow(Overflow.CLIP)
                      .px(rem(0.75))
                      .py(rem(0.375))
                      .lineHeight(1.3)
                      .bg(Look.PACKAGE)
                      .border(Border.solid(px(2), Look.PACKAGE_EDGE)))
          .select(":scope .typed .chip", s -> s.fontWeight(600))
          .select(":scope code.chip", s -> s.fontSize(rem(0.875)))
          .select(":scope .run", s -> s.relative())
          .select(":scope :is(.run, .path th:not(:first-child))", s -> s.ps(rem(3.5)))
          .select(":scope .run :is(.forms, .note)", s -> s.ms(rem(0.375)))
          // The wire passes behind the chips.
          .select(
              ":scope .typed::before, :scope .stem::after, :scope .run::before,"
                  + " :scope .fork .stem::before",
              s ->
                  s.content(CssContent.empty())
                      .absolute()
                      .insetInlineStart(zero())
                      .insetBlockStart(pct(50).minus(px(1)))
                      .blockSize(px(2))
                      .bg(Look.TRACE)
                      .animation(Animation.of(LIT, CssDuration.ms(900), Easing.easeOut())))
          .select(":scope .typed::before", s -> s.inlineSize(pct(100)))
          .select(":scope .stem::after", s -> s.insetInlineStart(rem(3.5)).insetInlineEnd(zero()))
          .select(":scope .run::before", s -> s.inlineSize(rem(3)))
          .select(
              ":scope .fork .stem::before",
              s -> s.insetBlockStart(zero()).blockSize(pct(100)).inlineSize(px(2)))
          .select(
              ":scope .fork.first .stem::before",
              s -> s.insetBlockStart(pct(50).minus(px(1))).blockSize(pct(50).plus(px(1))))
          .select(":scope .fork.last .stem::before", s -> s.blockSize(pct(50)))
          // A pad where the wire arrives.
          .select(
              ":scope .run::after",
              s ->
                  s.content(CssContent.empty())
                      .absolute()
                      .insetInlineStart(rem(2.875))
                      .insetBlockStart(pct(50).minus(px(4)))
                      .inlineSize(px(8))
                      .blockSize(px(8))
                      .bg(Look.PAD))
          .select(":scope .note", s -> s.fontSize(Tokens.FONT_SIZE_SM).textColor(Tokens.TEXT_MUTED))
          .on(
              FRAME.below(rem(40)),
              narrow ->
                  narrow
                      .select(":scope .path", s -> s.fontSize(rem(0.9375)))
                      .select(
                          ":scope .chip", s -> s.maxInlineSize(rem(6)).px(rem(0.5)).py(rem(0.25)))
                      .select(":scope code.chip", s -> s.fontSize(rem(0.75)))
                      .select(":scope :is(.run, .path th:not(:first-child))", s -> s.ps(rem(1.625)))
                      .select(":scope .run::before", s -> s.inlineSize(rem(1)))
                      .select(":scope .run::after", s -> s.insetInlineStart(rem(0.875))));
    }

    private static void results(ScopeStyle scope) {
      scope
          .select(
              ":scope .head",
              s ->
                  s.flex()
                      .flexWrap()
                      .itemsCenter()
                      .justifyBetween()
                      .gap(rem(1))
                      .mt(rem(2.5))
                      .pt(rem(0.875))
                      .borderBlockStart(Border.solid(px(3), Look.RULE)))
          .select(":scope .head h2", s -> s.fontSize(rem(1.375)))
          .select(":scope .kinds", s -> s.flex().flexWrap())
          .select(":scope .results", s -> s.listStyleNone())
          .select(
              ":scope .results > li",
              s ->
                  s.grid().gridColumns(TrackList.of(GridTrack.flexible())).gap(rem(1)).py(rem(1.5)))
          .select(
              ":scope .results > li + li",
              s -> s.borderBlockStart(Border.hairline(Tokens.BORDER_SUBTLE)))
          .select(
              ":scope .place",
              s ->
                  s.typography(Look.LABEL)
                      .fontSize(Tokens.FONT_SIZE_XS)
                      .textColor(Tokens.TEXT_MUTED)
                      .overflowWrapAnywhere())
          .select(":scope h3", s -> s.mt(rem(0.25)).fontSize(rem(1.25)).overflowWrapAnywhere())
          .select(
              ":scope h3 a",
              s ->
                  s.textColor(Tokens.TEXT_PRIMARY)
                      .textDecorationNone()
                      .on(State.HOVER, h -> h.underlineOffset(CssLength.em(0.15))))
          .select(
              ":scope .text",
              s ->
                  s.mt(rem(0.375))
                      .fontSize(rem(0.9375))
                      .lineHeight(1.55)
                      .textColor(Tokens.TEXT_MUTED)
                      .overflowWrapAnywhere())
          .select(
              ":scope mark",
              s ->
                  s.bg(Look.SIGNAL)
                      .textColor(Look.SIGNAL_INK)
                      .rounded(px(2))
                      .transition(Transition.controlFeedback()))
          .select(":scope .score", s -> s.typography(Look.LABEL).textColor(Tokens.TEXT_MUTED))
          .select(
              ":scope .score strong",
              s -> s.fontSize(rem(1.25)).fontWeight(680).textColor(Tokens.TEXT_PRIMARY))
          .select(":scope .why", s -> s.tabularNums())
          .select(":scope .why ul", s -> s.listStyleNone().mt(rem(0.375)).grid().gap(rem(0.5)))
          .select(
              ":scope .why li",
              s ->
                  s.grid()
                      .gridColumns(TrackList.of(GridTrack.flexible(), GridTrack.maxContent()))
                      .itemsBaseline()
                      .colGap(rem(0.5))
                      .fontSize(Tokens.FONT_SIZE_SM)
                      .lineHeight(1.35))
          .select(":scope .why .forms", s -> s.fontWeight(600).overflowWrapAnywhere())
          .select(
              ":scope .track",
              s -> s.gridColumn(GridPlacement.between(1, -1)).blockSize(px(4)).mt(px(3)))
          .select(
              ":scope .extent",
              s -> s.block().blockSize(px(4)).minInlineSize(px(2)).rounded(px(2)).bg(Look.TRACE))
          .select(":scope .more", s -> s.mt(rem(0.5)))
          .on(
              FRAME.atLeast(rem(52)),
              wide ->
                  wide.select(
                      ":scope .results > li",
                      s -> s.gridColumns(TrackList.of(GridTrack.flexible(), rem(19))).gap(rem(3))));
      // Pointing at a word leaves only its own marks lit.
      for (var channel = 0; channel < CHANNELS; channel++) {
        var stem = "[data-stem=\"" + channel + "\"]";
        scope
            .select(
                ":scope:has(:is(tr, .why li)" + stem + ":hover) mark:not(" + stem + ")",
                s -> s.bg(CssColor.transparent()).textColor(Tokens.TEXT_MUTED))
            .select(
                ":scope:has(:is(tr, .why li)" + stem + ":hover) .why li" + stem + " .extent",
                s -> s.bg(Look.SIGNAL_LINE));
      }
    }
  }
}
