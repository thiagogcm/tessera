package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;
import static dev.nthings.tessera.css.CssLength.zero;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.components.ColorSchemeToggle;
import dev.nthings.tessera.components.SearchPalette;
import dev.nthings.tessera.core.AriaCurrent;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.css.TransitionKey;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.components.SocialMeta;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.page.SeoMetadata;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// The frame of every page: the bar above, the title block of the drawing below.
public final class Shell {
  public static final String NAME = "NThings";
  private static final ElementRef CONTENT = ElementRef.page("content");

  private record Entry(String path, String label) {}

  private static final List<Entry> NAV =
      List.of(
          new Entry("/projects/", "Projects"),
          new Entry("/blog/", "Blog"),
          new Entry("/about/", "About"));

  /// The commit a page was made from. `url` shows it, when it is published.
  public record Revision(String commit, String date, @Nullable String url) {}

  private final Revision revision;

  public Shell(Revision revision) {
    this.revision = revision;
  }

  /// A page at `path` whose main content is `body`. The front page has an empty `title`.
  public PageDocument page(String path, String title, String description, DocumentContent body) {
    return page(path, title, description, revision, body);
  }

  /// A page made from `source`, such as the documentation of a project.
  public PageDocument page(
      String path, String title, String description, Revision source, DocumentContent body) {
    var search =
        SearchPalette.of()
            .scopeId("search")
            .index("/search-index.json")
            .placeholder("Search projects, docs and posts")
            .triggerLabel("Search")
            .resultContent(result ->
                fragment(
                    span(result.item().title()).fontWeight(600),
                    span(result.item().href())
                        .ariaHidden(true)
                        .fontFamily(Tokens.FONT_MONO)
                        .fontSize(Tokens.FONT_SIZE_XS)
                        .textColor(Tokens.TEXT_MUTED)))
            .scopeStyles(scope -> scope.part(SearchPalette.RESULT, row -> row.gap(rem(1))));
    NAV.forEach(entry -> search.item("Pages", entry.path(), entry.label()));
    search.item("Pages", "/search/", "Search with Lucene");
    var root =
        DocumentElement.of(div().attr("class", "sheet").flex().flexCol().flexGrow(1))
            .children(
                a(CONTENT, "Skip to content")
                    .boolAttr("data-search-ignore")
                    .fixed()
                    .insetBlockStart(px(0))
                    .insetInlineStart(px(0))
                    .zIndex(30)
                    .px(rem(1))
                    .py(rem(0.75))
                    .bg(Look.SIGNAL)
                    .textColor(Look.SIGNAL_INK)
                    .translate(Translation.y(CssLength.pct(-110)))
                    .on(State.FOCUS_VISIBLE, s -> s.translate(Translation.none())),
                new Bar(path, search),
                DocumentElement.of(main().id(CONTENT).tabIndex(-1).flexGrow(1).minInlineSize(px(0)))
                    .child(body),
                new TitleBlock(title.isEmpty() ? "Front page" : title.replace(" | ", ", "), source),
                Documents.deferred(search, 10));
    var social =
        SocialMeta.of(title.isEmpty() ? NAME : title)
            .withSiteName(NAME)
            .withDescription(description);
    return PageDocument.of(title.isEmpty() ? NAME : title + " | " + NAME, root)
        .withDescription(description)
        .withSeo(SeoMetadata.defaults().withSocial(social));
  }

  /// The name as the logo writes it: `n::things`.
  static TagElement wordmark() {
    return span(
            span("n").textColor(Tokens.ACCENT_PRIMARY),
            span("::").textColor(Tokens.TEXT_MUTED),
            span("things"))
        .fontWeight(740)
        .fontStretch(118)
        .letterSpacing(CssLength.em(-0.03));
  }

  private record Bar(String path, SearchPalette search) implements Scope {
    private static final Container FRAME = Container.named("bar", Container.Type.INLINE_SIZE);

    private enum Header {
      WRAPPED,
      TIGHT,
      COMPACT,
      FULL
    }

    private static final Breakpoints<Header> WIDTHS =
        Breakpoints.of(FRAME, Header.WRAPPED)
            .at(rem(20), Header.TIGHT)
            .at(rem(24), Header.COMPACT)
            .at(rem(42), Header.FULL);

    private static final GridAreas COMPACT = GridAreas.of("brand tools", "links links");

    @Override
    public String scopeName() {
      return "bar";
    }

    @Override
    public void configureScope(ScopeStyle scope) {
      scope
          .root(s ->
              s.container(FRAME)
                  .sticky()
                  .insetBlockStart(px(0))
                  .zIndex(20)
                  .bg(Tokens.SURFACE_CANVAS)
                  .borderBlockEnd(Border.hairline(Tokens.BORDER_SUBTLE)))
          .select(
              ":scope > div",
              s ->
                  s.flex()
                      .itemsCenter()
                      .gap(CssLength.fluid(rem(0.75), CssLength.dvw(3), rem(2)))
                      .styles(Look.column())
                      .minBlockSize(rem(3.75)))
          .select(
              ":scope .brand",
              s -> s.fontSize(rem(1.25)).textColor(Tokens.TEXT_PRIMARY).textDecorationNone())
          .select(
              ":scope nav",
              s -> s.flex().gap(CssLength.fluid(rem(0.75), CssLength.dvw(2.5), rem(1.75))))
          .select(
              ":scope nav a",
              s ->
                  s.relative()
                      .py(rem(0.5))
                      .fontSize(rem(1))
                      .fontWeight(540)
                      .textColor(Tokens.TEXT_MUTED)
                      .textDecorationNone()
                      .transition(Transition.controlFeedback())
                      .on(State.HOVER, h -> h.textColor(Tokens.TEXT_PRIMARY)))
          .select(
              ":scope nav a[aria-current]",
              s ->
                  s.textColor(Tokens.TEXT_PRIMARY)
                      .backgroundImage(
                          CssImage.linearGradient(
                              0,
                              new CssImage.Stop(Look.SIGNAL, rem(0.5)),
                              new CssImage.Stop(CssColor.transparent(), rem(0.5)),
                              new CssImage.Stop(CssColor.transparent(), CssLength.pct(100)))))
          .select(":scope .tools", s -> s.flex().itemsCenter().gap(rem(0.5)).ms(CssLength.auto()))
          .on(WIDTHS.below(Header.FULL), narrow -> narrow.select(":scope .roomy", s -> s.hidden()))
          .on(
              WIDTHS.below(Header.COMPACT),
              phone ->
                  phone
                      .select(":scope > div", s -> s.gap(rem(0.625)))
                      .select(":scope .brand", s -> s.fontSize(rem(1.125)))
                      .select(":scope nav", s -> s.gap(rem(0.625)))
                      .select(":scope nav a", s -> s.fontSize(rem(0.9375)))
                      .select(":scope .tools", s -> s.gap(zero())))
          // The links get a line of their own.
          .on(
              WIDTHS.only(Header.WRAPPED),
              small ->
                  small
                      .select(
                          ":scope > div",
                          s ->
                              s.grid()
                                  .rowGap(zero())
                                  .gridAreas(COMPACT)
                                  .gridColumns(
                                      TrackList.of(GridTrack.fr(1), GridTrack.maxContent())))
                      .select(":scope .brand", COMPACT.area("brand"))
                      .select(":scope .tools", COMPACT.area("tools"))
                      .select(":scope nav", COMPACT.area("links")))
          .on(WIDTHS.only(Header.FULL), roomy -> roomy.select(":scope .narrow", s -> s.hidden()));
    }

    @Override
    public TagElement expand(ViewContext context) {
      var links = nav().ariaLabel("Main");
      for (var entry : NAV) {
        var link = a(entry.path(), entry.label());
        if (path.equals(entry.path())) {
          link.ariaCurrent(AriaCurrent.PAGE);
        } else if (path.startsWith(entry.path())) {
          link.ariaCurrent(AriaCurrent.TRUE);
        }
        links.child(link);
      }
      return header(
              div(
                  a("/", wordmark()).attr("class", "brand").ariaLabel("n::things, home"),
                  links,
                  div(
                          span(search.triggerButton()).attr("class", "roomy"),
                          span(search.triggerIcon()).attr("class", "narrow"),
                          ColorSchemeToggle.of().animated())
                      .attr("class", "tools")))
          .boolAttr("data-search-ignore")
          .styles(Look.gutter())
          .transitionKey(TransitionKey.of("bar"));
    }
  }

  /// The title block that closes an engineering drawing: what it is, who drew it, which revision.
  private record TitleBlock(String sheet, Revision revision) implements Scope {
    private static final Container FRAME =
        Container.named("title-block", Container.Type.INLINE_SIZE);

    @Override
    public String scopeName() {
      return "title-block";
    }

    @Override
    public void configureScope(ScopeStyle scope) {
      scope
          .root(s ->
              s.container(FRAME)
                  .styles(Look.gutter())
                  .pt(CssLength.fluid(rem(3), CssLength.dvw(7), rem(6)))
                  .pb(CssLength.fluid(rem(1), CssLength.dvw(3), rem(2))))
          .select(
              ":scope > dl",
              s ->
                  s.grid()
                      .gridColumns(TrackList.equal(2))
                      .styles(Look.column())
                      .gap(px(1))
                      .bg(Look.RULE)
                      .border(Border.solid(px(2), Look.RULE)))
          .select(
              ":scope > dl > div",
              s -> s.bg(Tokens.SURFACE_CANVAS).px(rem(1)).py(rem(0.75)).minInlineSize(px(0)))
          .select(":scope > dl > div:last-child", s -> s.colSpan(2))
          .on(
              FRAME.atLeast(rem(60)),
              wide ->
                  wide.select(
                          ":scope > dl",
                          s ->
                              s.gridColumns(
                                  TrackList.of(
                                      GridTrack.fr(3),
                                      GridTrack.fr(5),
                                      GridTrack.fr(6),
                                      GridTrack.fr(4),
                                      GridTrack.fr(4))))
                      .select(":scope > dl > div:last-child", s -> s.colSpan(1)))
          .select(":scope dt", s -> s.typography(Look.LABEL).textColor(Tokens.TEXT_MUTED))
          .select(":scope dd", s -> s.fontWeight(560).flex().flexWrap().colGap(rem(1)));
    }

    private static TagElement field(String label, TagElement... values) {
      return div(dt(label), dd().children(values));
    }

    @Override
    public TagElement expand(ViewContext context) {
      return footer(
          dl(
              field("Drawing", a("/", NAME)),
              field("Sheet", span(sheet)),
              field(
                  "Drawn by",
                  span("Thiago Moura"),
                  a("https://github.com/thiagogcm", "GitHub"),
                  a("https://linkedin.com/in/thiago-moura-77a30030", "LinkedIn")),
              field("Built with", span("Tessera, in Java")),
              field(
                  "Revision",
                  span(revision.date()),
                  revision.url() == null
                      ? span(revision.commit()).textColor(Tokens.TEXT_MUTED)
                      : a(revision.url(), revision.commit()))));
    }
  }
}
