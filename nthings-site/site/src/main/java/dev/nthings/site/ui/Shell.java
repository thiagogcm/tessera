package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

import module dev.nthings.tessera.compiler;
import module java.base;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.components.ColorSchemeToggle.Choice;
import org.jspecify.annotations.Nullable;

/// Navigation, search and provenance shared by every page.
public final class Shell {
  public static final String NAME = "NThings";
  private static final ElementRef CONTENT = ElementRef.page("content");

  private record Entry(String path, String label) {}

  private static final List<Entry> NAV =
      List.of(
          new Entry("/", "Home"),
          new Entry("/projects/", "Projects"),
          new Entry("/#labs", "Labs"),
          new Entry("/blog/", "Writing"),
          new Entry("/about/", "About"));

  /// The commit a page was made from. `url` shows it, when it is published.
  public record Revision(String commit, String date, @Nullable String url) {}

  private Shell() {}

  /// The chrome around `page`, which was made from `source`.
  public static Content wrap(SiteRoute page, Revision source) {
    var path = page.path();
    var document = page.document();
    var search =
        SearchPalette.of()
            .scopeId("search")
            .index("/search-index.json")
            .placeholder("Search projects, docs and posts")
            .triggerLabel("Search")
            .triggerContent(label ->
                fragment(
                    Glyph.SEARCH.icon(),
                    span(label),
                    span(kbd("Ctrl").boolAttr("data-mod-key"), kbd("K"))
                        .ariaHidden(true)
                        .attr("class", "hint")))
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
        div()
            .attr("class", path.equals("/") ? "sheet landing" : "sheet")
            .flex()
            .flexCol()
            .flexGrow(1)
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
                    .translate(Translation.y(pct(-110)))
                    .on(State.FOCUS_VISIBLE, s -> s.translate(Translation.none())),
                new Bar(path, search),
                main()
                    .id(CONTENT)
                    .tabIndex(-1)
                    .flexGrow(1)
                    .minInlineSize(px(0))
                    .child(document.body()),
                credits(source),
                Documents.deferred(search, 10));
    var social =
        SocialMeta.of(document.title())
            .withSiteName(NAME)
            .withDescription(Objects.requireNonNull(document.description()));
    return fragment(social, root);
  }

  public static final String LINKEDIN = "https://linkedin.com/in/thiago-moura-77a30030";
  public static final String GITHUB = "https://github.com/thiagogcm";

  /// Pair a linked title with its destination, including when navigating back to a list.
  public static TransitionKey heading(String path) {
    return TransitionKey.of("title-" + path);
  }

  public static void document(ScopeStyle document) {
    document.stylesheet(css("shell"));
  }

  static String css(String name) {
    try (var file = Shell.class.getResourceAsStream("/dev/nthings/site/" + name + ".css")) {
      return new String(Objects.requireNonNull(file).readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException error) {
      throw new UncheckedIOException(error);
    }
  }

  private record Bar(String path, SearchPalette search) implements DocumentComponent {
    @Override
    public Content expand(DocumentContext context) {
      var links = nav().ariaLabel("Main");
      var lab = path.endsWith("/demo/") || path.equals("/search/");
      for (var entry : NAV) {
        var link = a(entry.path(), entry.label());
        if (path.equals(entry.path())) {
          link.ariaCurrent(AriaCurrent.PAGE);
        } else if (lab
            ? entry.path().equals("/#labs")
            : !entry.path().equals("/") && path.startsWith(entry.path())) {
          link.ariaCurrent(AriaCurrent.TRUE);
        }
        links.child(link);
      }
      var theme =
          ColorSchemeToggle.of()
              .choices(Choice.DARK, Choice.LIGHT)
              .choiceContent(current -> (current == Choice.DARK ? Glyph.SUN : Glyph.MOON).icon())
              .actionLabel(
                  next -> next == Choice.LIGHT ? "Switch to light mode" : "Switch to dark mode")
              .animated()
              .unstyled();
      return header(
              div(
                  a(
                          "/",
                          img("/favicon.svg", "")
                              .ariaHidden(true)
                              .attr("width", "42")
                              .attr("height", "42"),
                          span(NAME))
                      .attr("class", "brand")
                      .ariaLabel("NThings home"),
                  links,
                  div(
                          search
                              .triggerButton()
                              .rounded(rem(2))
                              .p(px(0))
                              .fontSize(rem(.91))
                              .fontWeight(480)
                              .textColor(Tokens.TEXT_PRIMARY)
                              .bg(
                                  CssColor.lightDark(
                                      CssColor.hex("#ffffffe0"), CssColor.hex("#0e192d99")))
                              .borderColor(
                                  CssColor.lightDark(
                                      CssColor.hex("#375b7f29"), CssColor.hex("#d3ecff29"))),
                          theme)
                      .attr("class", "tools")))
          .attr("class", "mast")
          .boolAttr("data-search-ignore")
          .transitionKey(TransitionKey.of("bar"));
    }
  }

  private static TagElement credits(Revision revision) {
    var commit =
        revision.url() == null ? span(revision.commit()) : a(revision.url(), revision.commit());
    return footer(
            div(
                span(
                    text("Built in Java with "),
                    a("https://github.com/thiagogcm/tessera", "Tessera")),
                span(text(revision.date() + " · "), commit).attr("class", "revision"),
                div(a(GITHUB, "GitHub"), a(LINKEDIN, "LinkedIn"))))
        .boolAttr("data-search-ignore")
        .attr("class", "credits");
  }
}
