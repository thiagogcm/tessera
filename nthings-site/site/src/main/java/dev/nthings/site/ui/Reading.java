package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;
import static dev.nthings.tessera.css.CssLength.zero;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.components.Link;
import dev.nthings.tessera.components.ScrollProgressBar;
import dev.nthings.tessera.core.AriaCurrent;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.DocumentScope;
import dev.nthings.tessera.document.PageScript;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// A page to read: the pages around it on one side, the text, and its contents on the other side.
/// In a narrow window the two lists fold above the text.
public record Reading(
    IntoElement title, @Nullable Index index, DocumentContent text, @Nullable IntoElement after)
    implements DocumentScope {

  /// The pages of one project, in reading order.
  public record Index(String label, List<Link> links, String current) {}

  static final Container FRAME = Container.named("reading", Container.Type.INLINE_SIZE);

  @Override
  public String scopeName() {
    return "reading";
  }

  private static final PageScript NAVIGATION =
      PageScript.fromResource("contents", Reading.class, "/dev/nthings/site/scripts/contents.js");

  private static final CssLength INDEX_WIDTH = rem(52);
  static final CssLength OUTLINE_WIDTH = rem(68);

  private enum Columns {
    STACKED,
    INDEX,
    BOTH
  }

  private static final Breakpoints<Columns> WIDTHS =
      Breakpoints.of(FRAME, Columns.STACKED)
          .at(INDEX_WIDTH, Columns.INDEX)
          .at(OUTLINE_WIDTH, Columns.BOTH);
  private static final CssLength GAP =
      FluidRange.container(rem(50), rem(100)).scale(rem(2), rem(4));
  private static final ResponsiveGrid GUIDE =
      ResponsiveGrid.of(
          WIDTHS,
          mode ->
              switch (mode) {
                case STACKED -> GridTemplate.of("index", "outline", "article");
                case INDEX ->
                    GridTemplate.of("index outline", "index article")
                        .columns(rem(12.5), GridTrack.flexible());
                case BOTH ->
                    GridTemplate.of("index article outline")
                        .columns(rem(12.5), GridTrack.flexible(), rem(14));
              });

  /// Firefox ignores ::details-content in @scope. Each disclosure becomes a visible sidebar when
  /// its column fits, without losing its native open state on a narrow screen.
  public static void document(ScopeStyle document) {
    document
        .select(
            "details:is(.index, .outline) > summary",
            s ->
                s.typography(Look.LABEL)
                    .fontSize(rem(1))
                    .fontWeight(660)
                    .relative()
                    .cursor(Cursor.POINTER)
                    .listStyleNone()
                    .bg(Look.PACKAGE)
                    .textColor(Tokens.TEXT_PRIMARY)
                    .rounded(Tokens.RADIUS_MD)
                    .border(Border.hairline(Tokens.BORDER_SUBTLE))
                    .ps(rem(0.875))
                    .pe(rem(3))
                    .py(rem(0.75))
                    .on(
                        State.anyOf(State.HOVER, State.FOCUS_VISIBLE),
                        h -> h.borderColor(Look.TRACE)))
        .select(
            "details:is(.index, .outline) > summary::after",
            s ->
                s.content(CssContent.decorative("+"))
                    .absolute()
                    .insetInlineEnd(rem(0.75))
                    .insetBlockStart(CssLength.pct(50))
                    .translate(Translation.of(zero(), CssLength.pct(-50)))
                    .inlineSize(rem(1.25))
                    .lineHeight(1.25)
                    .textAlign(TextAlign.CENTER)
                    .textColor(Look.SIGNAL_INK)
                    .bg(Look.SIGNAL))
        .select(
            "details:is(.index, .outline)[open] > summary::after",
            s -> s.content(CssContent.decorative("−")));
    sidebar(document, "details.index", INDEX_WIDTH);
    sidebar(document, "details.outline", OUTLINE_WIDTH);
  }

  private static void sidebar(ScopeStyle document, String selector, CssLength width) {
    document.on(
        FRAME.atLeast(width),
        wide ->
            wide.select(
                    selector + "::details-content",
                    s -> s.contentVisible().blockSize(CssLength.auto()))
                .select(selector + " > summary", s -> s.hidden()));
  }

  @Override
  public void configureScope(ScopeStyle scope) {
    scope
        .root(s ->
            s.container(FRAME)
                .styles(Look.gutter())
                .pt(CssLength.fluid(rem(1.5), CssLength.dvw(4), rem(3))))
        .select(
            ":scope > .frame",
            s ->
                s.grid()
                    .gridColumns(TrackList.of(GridTrack.flexible()))
                    .rowGap(rem(1.5))
                    .styles(Look.column()))
        .select(":scope > .frame.indexed", s -> s.styles(GUIDE).colGap(GAP))
        .select(":scope .index", GUIDE.area("index"))
        .select(":scope .frame.indexed .text", GUIDE.area("article"))
        .select(":scope .frame.indexed .contents", GUIDE.area("outline"))
        .select(":scope .text", s -> s.minInlineSize(zero()))
        .select(":scope .title", s -> s.mb(rem(2.25)).maxInlineSize(rem(46)).overflowWrapAnywhere())
        .select(":scope > .frame:not(.indexed) .text", s -> s.fontSize(rem(1.125)).lineHeight(1.65))
        .select(":scope .contents:not(:has(nav))", s -> s.hidden())
        .on(
            WIDTHS.only(Columns.STACKED),
            small ->
                small
                    .select(":scope > .frame.indexed", s -> s.rowGap(zero()))
                    .select(":scope .frame.indexed .text", s -> s.mt(rem(1.5)))
                    .select(":scope .index:has(+ .contents nav)", s -> s.mb(rem(0.625)))
                    .select(
                        ":scope .index > nav",
                        s -> s.maxBlockSize(CssLength.dvh(55)).overflowY(Overflow.AUTO)))
        .select(":scope .index > nav > strong", s -> s.hidden())
        .select(":scope .index ul", s -> s.listStyleNone().typography(Look.LABEL).py(rem(0.5)))
        .select(
            ":scope .index a",
            s ->
                s.block()
                    .px(rem(0.75))
                    .py(rem(0.4375))
                    .rounded(Tokens.RADIUS_SM)
                    .textColor(Tokens.TEXT_MUTED)
                    .textDecorationNone()
                    .on(State.HOVER, h -> h.textColor(Tokens.TEXT_PRIMARY)))
        .select(
            ":scope .index a[aria-current]",
            s ->
                s.bg(Tokens.SURFACE_SUBTLE)
                    .textColor(Tokens.TEXT_PRIMARY)
                    .fontWeight(600)
                    .shadow(Shadow.inset(zero(), zero(), zero(), Look.SIGNAL_LINE).offsetX(px(3))))
        .on(
            WIDTHS.atLeast(Columns.INDEX),
            medium ->
                medium
                    .select(
                        ":scope .index",
                        s ->
                            s.sticky()
                                .insetBlockStart(rem(6.75))
                                .selfStart()
                                .maxBlockSize(CssLength.dvh(100).minus(rem(7.75)))
                                .overflowY(Overflow.AUTO))
                    .select(
                        ":scope .index > nav > strong",
                        s ->
                            s.block()
                                .typography(Look.LABEL)
                                .px(rem(0.75))
                                .mb(rem(0.75))
                                .fontWeight(680))
                    .select(":scope .index ul", s -> s.pt(zero())))
        .on(
            WIDTHS.only(Columns.BOTH),
            wide ->
                wide.select(
                        ":scope > .frame:not(.indexed)",
                        s ->
                            s.gridColumns(TrackList.of(GridTrack.minmax(zero(), rem(45)), rem(14)))
                                .justifyCenter()
                                .colGap(GAP))
                    .select(
                        ":scope > .frame:not(:has(.contents nav)):not(.indexed)",
                        s -> s.gridColumns(TrackList.of(GridTrack.minmax(zero(), rem(45)))))
                    .select(
                        ":scope .frame:not(.indexed) .contents",
                        s -> s.gridColumn(GridPlacement.at(2)).gridRow(GridPlacement.at(1)))
                    .select(
                        ":scope .frame:not(.indexed) .text", s -> s.gridRow(GridPlacement.at(1)))
                    .select(
                        ":scope .contents",
                        s ->
                            s.sticky()
                                .insetBlockStart(rem(6.75))
                                .selfStart()
                                .maxBlockSize(CssLength.dvh(100).minus(rem(7.75)))
                                .overflowY(Overflow.AUTO)
                                .scrollbarWidthNone()));
  }

  @Override
  public DocumentElement expand(DocumentContext context) {
    context.contributeScript(NAVIGATION);
    var main =
        DocumentElement.of(div().attr("class", "text"))
            .children(div(title).attr("class", "title"), text);
    if (after != null) {
      main.child(after);
    }
    var frame = DocumentElement.of(div().attr("class", index == null ? "frame" : "frame indexed"));
    if (index != null) {
      var links = ul();
      for (var link : index.links()) {
        var item = a(link.href(), link.label());
        if (link.href().equals(index.current())) {
          item.ariaCurrent(AriaCurrent.PAGE);
        }
        links.child(li(item));
      }
      frame.child(
          details(
                  summary(index.label()),
                  nav(strong(index.label()), links).ariaLabel(index.label()))
              .attr("class", "index")
              .boolAttr("data-search-ignore"));
    }
    var outline =
        DocumentElement.of(
                div()
                    .attr("class", "contents")
                    .boolAttr("data-follow")
                    .boolAttr("data-search-ignore"))
            .child(Contents.of());
    return DocumentElement.of(
        div(),
        ScrollProgressBar.of().thickness(px(3)).color(Look.SIGNAL_LINE),
        frame.children(outline, main));
  }
}
