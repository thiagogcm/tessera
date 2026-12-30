package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.components.SearchPalette;
import dev.nthings.tessera.core.AriaCurrent;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.css.TransitionKey;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.components.SocialMeta;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.page.SeoMetadata;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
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
        DocumentElement.of(
                div()
                    .attr("class", path.equals("/") ? "sheet landing" : "sheet")
                    .flex()
                    .flexCol()
                    .flexGrow(1))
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
                credits(source),
                Documents.deferred(search, 10));
    var social =
        SocialMeta.of(title.isEmpty() ? NAME : title)
            .withSiteName(NAME)
            .withDescription(description);
    return PageDocument.of(title.isEmpty() ? NAME : title + " | " + NAME, root)
        .withDescription(description)
        .withSeo(SeoMetadata.defaults().withSocial(social));
  }

  public static final String LINKEDIN = "https://linkedin.com/in/thiago-moura-77a30030";
  public static final String GITHUB = "https://github.com/thiagogcm";
  private static final PageScript APPEARANCE =
      PageScript.fromResource("appearance", Shell.class, "/dev/nthings/site/scripts/appearance.js")
          .withBlockingRender();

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
    public DocumentContent expand(DocumentContext context) {
      context.contributeScript(APPEARANCE);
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
          button(Glyph.SUN.icon(), Glyph.MOON.icon())
              .attr("type", "button")
              .attr("class", "appearance")
              .ariaLabel("Switch to light mode")
              .boolAttr("hidden");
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
