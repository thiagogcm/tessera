package dev.nthings.site;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.site.content.Library;
import dev.nthings.site.content.MarkdownSource;
import dev.nthings.site.content.Post;
import dev.nthings.site.content.Project;
import dev.nthings.site.design.Look;
import dev.nthings.site.diagram.Diagram;
import dev.nthings.site.ecosystem.Rehearsal;
import dev.nthings.site.examples.Card;
import dev.nthings.site.examples.Mark;
import dev.nthings.site.lab.search.Related;
import dev.nthings.site.ui.Actions;
import dev.nthings.site.ui.Article;
import dev.nthings.site.ui.Code;
import dev.nthings.site.ui.Facts;
import dev.nthings.site.ui.Home;
import dev.nthings.site.ui.Listing;
import dev.nthings.site.ui.Loop;
import dev.nthings.site.ui.Nearby;
import dev.nthings.site.ui.Pulse;
import dev.nthings.site.ui.Reading;
import dev.nthings.site.ui.Section;
import dev.nthings.site.ui.Shell;
import dev.nthings.site.ui.Symbols;
import dev.nthings.site.ui.Trial;
import dev.nthings.tessera.components.DocPager;
import dev.nthings.tessera.components.Heading;
import dev.nthings.tessera.components.Link;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.TextWrap;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.markdown.Fence;
import dev.nthings.tessera.markdown.Markdown;
import dev.nthings.tessera.site.SearchMetadata;
import dev.nthings.tessera.site.SiteRoute;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;

/// Every page of the site.
final class Pages {
  /// The route of the search page.
  static final String SEARCH = "/search";

  private static final String TAGLINE =
      "Thiago Moura’s open-source Java projects, interactive labs and writing.";

  /// Where a library can be tried, under the page of its project.
  private record Bench(String about, Trial trial) {}

  private static final String ADF4J = "adf4j";
  private static final String DEMO = "demo/";

  private static final String GATEWAY =
      "Send checkout traces through otlp4j. Change the sampling rules, take the backend offline and watch the queue recover. The gateway runs locally in WebAssembly.";
  private static final String TRIAL =
      "Choose a sample or open a public Confluence page. Select any part to see its JSON, the Java that builds it and the Markdown adf4j writes.";
  private static final String SEARCH_TITLE = "Search with Lucene";
  private static final String LUCENE =
      "Search this site with Apache Lucene running in your browser. Try a typo or a Java class name, then inspect the score for each match.";

  private static final String WEBSITE = "website";

  /// The post that a small ecosystem goes with.
  private static final String VERIFICATION = "code-is-cheap-verification-is-not";

  private static final ElementRef LOOP = ElementRef.page("try-the-loop");
  private static final String REHEARSAL =
      "This is not Atacama or the server of the post, but a small model made for this page: a"
          + " server, two apps, a bank, a customer and a directory. Put a defect in the server. Its"
          + " own checks still pass, and only the complete flow shows what is wrong. Every case ran"
          + " when this site was built, and the page shows what it recorded.";

  private final Library library;
  private final Map<String, PublicTypes> surfaces = new LinkedHashMap<>();
  private final Shell shell;

  private final Trial.Labs labs;
  private final @Nullable Findings findings;

  /// The benches by the slug of their project.
  private final Map<String, Bench> benches;

  /// What Lucene made of the text of all pages.
  ///
  /// @param index what the search page searches
  /// @param related sections to read next, by the path of the page they are for
  record Findings(byte[] index, Map<String, List<Related>> related) {}

  /// Without `findings`, the search page has only its heading, and no page has related sections.
  Pages(Library library, Shell shell, Trial.Labs labs, @Nullable Findings findings) {
    this.findings = findings;
    this.library = library;
    library.projects().forEach(p -> surfaces.put(p.slug(), new PublicTypes(p)));
    this.shell = shell;
    this.labs = labs;
    benches =
        Map.of(
            ADF4J,
            new Bench(TRIAL, Trial.adf4j(labs)),
            "otlp4j",
            new Bench(GATEWAY, Trial.otlp4j(labs)));
  }

  List<SiteRoute> routes() {
    var routes = new ArrayList<SiteRoute>();
    routes.add(home());
    routes.add(projects());
    for (var project : library.projects()) {
      routes.add(project(project));
      for (var doc : project.docs()) {
        routes.add(doc(project, doc));
      }
      if (!project.surface().packages().isEmpty()) {
        routes.add(types(project));
      }
      var bench = benches.get(project.slug());
      if (bench != null) {
        routes.add(bench(project, bench));
      }
    }
    routes.add(blog());
    library.posts().forEach(post -> routes.add(post(post)));
    routes.add(About.route(shell, library.about()));
    routes.add(search());
    routes.add(notFound());
    return routes;
  }

  /// The Markdown of a page of `project`, with the names in its compiled examples.
  private DocumentContent markdown(Project project, Project.Doc doc) {
    var symbols = new LinkedHashMap<Card, Symbols.Symbol>();
    var text =
        markdown(
            doc.source(),
            project::href,
            code -> {
              var marks = project.examples().marks(doc.file(), code.line());
              return new Code(
                  code.language(),
                  code.code(),
                  marks == null ? null : compiled(project, doc, marks, symbols));
            });
    return symbols.isEmpty()
        ? text
        : Documents.fragment(text, new Symbols(List.copyOf(symbols.values())));
  }

  /// Adds to `symbols` what `marks` stand for.
  private Code.Compiled compiled(
      Project project, Project.Doc doc, List<Mark> marks, Map<Card, Symbols.Symbol> symbols) {
    var names = new ArrayList<Code.Name>();
    for (var mark : marks) {
      var known = symbols.get(mark.card());
      var symbol = known == null ? symbol(project, doc, mark.card(), symbols.size() + 1) : known;
      symbols.put(mark.card(), symbol);
      names.add(new Code.Name(mark.start(), mark.end(), symbol, known == null));
    }
    var commit = Objects.requireNonNull(project.revision()).commit();
    return new Code.Compiled(
        names, commit, project.commitUrl(), surfaces.get(project.slug()).usedBy(marks));
  }

  /// A name leads to the page that explains it, unless the reader is there, or to its declaration.
  private static Symbols.Symbol symbol(Project project, Project.Doc doc, Card card, int number) {
    var ref = ElementRef.page("name-" + number);
    var guide = project.guide(card).orElse(doc);
    if (!guide.equals(doc)) {
      return new Symbols.Symbol(
          ref, card, project.href(card.guide()), "Explained in " + guide.title());
    }
    var reference = card.reference();
    return reference == null
        ? new Symbols.Symbol(ref, card, null, null)
        : new Symbols.Symbol(ref, card, reference.url(), reference.label());
  }

  /// The Markdown of a page. `resolver` maps the destinations of its links, and `code` renders its
  /// code samples.
  private static DocumentContent markdown(
      MarkdownSource source,
      UnaryOperator<String> resolver,
      Function<Fence, ? extends DocumentContent> code) {
    return new Article(
        source.render(
            Markdown.of()
                .withHeadingPermalinks()
                .withSmartPunctuation()
                .withUrlResolver(resolver)
                .withCode(code)
                .withFence("mermaid", fence -> Diagram.of(source.file(), fence.code()))));
  }

  private static SearchMetadata search(
      String title, String category, @Nullable String description) {
    var search = SearchMetadata.of(title).withCategory(category);
    return description == null ? search : search.withDescription(description);
  }

  private static TagElement opening(String title, @Nullable String lead) {
    var opening =
        hgroup(
            h1(title)
                .fontSize(CssLength.fluid(rem(2.125), CssLength.dvw(4.5), rem(3.25)))
                .fontWeight(620));
    return lead == null
        ? opening
        : opening.child(
            p(lead)
                .mt(rem(0.75))
                .fontSize(rem(1.25))
                .lineHeight(1.45)
                .textColor(Tokens.TEXT_MUTED)
                .textWrap(TextWrap.PRETTY));
  }

  private SiteRoute home() {
    var body =
        new Home(
            "/projects/otlp4j/" + DEMO,
            "/projects/" + ADF4J + "/" + DEMO,
            SEARCH + "/",
            library.posts(),
            Pulse.of(library.projects(), LocalDate.now()));
    return SiteRoute.of("/", shell.page("/", "", TAGLINE, body))
        .withSearch(search("Home", "Pages", TAGLINE));
  }

  private static Section labHeader(
      String path, String title, String description, @Nullable Project project) {
    var links =
        div(a("/#labs", "All labs"))
            .typography(Look.LABEL)
            .mb(rem(0.875))
            .boolAttr("data-search-ignore");
    if (project != null) {
      links.children(
          span(" / ").ariaHidden(true).textColor(Tokens.TEXT_MUTED).mx(rem(0.5)),
          a(project.path(), project.title() + " docs"));
    }
    return new Section(
        div(links, opening(title, null).transitionKey(Shell.heading(path))), text(description));
  }

  private SiteRoute bench(Project project, Bench bench) {
    var path = project.path() + DEMO;
    var title = project.slug().equals(ADF4J) ? "Document converter" : "Trace explorer";
    // The bench is excluded from search. Generate its sample and image only for publication.
    var header = labHeader(path, title, bench.about(), project);
    var body = findings == null ? header : Documents.fragment(header, bench.trial());
    return SiteRoute.of(path, shell.page(path, title, bench.about(), body))
        .withSearch(search(title, "Projects", "Try the library in the browser"));
  }

  private static Listing.Entry entry(Post post) {
    return new Listing.Entry(
        post.title(),
        post.description(),
        post.path(),
        Look.DAY.format(post.date()),
        post.minutes() + " min read");
  }

  private SiteRoute projects() {
    var entries =
        library.projects().stream()
            .map(project ->
                new Listing.Entry(
                    project.title(),
                    project.description(),
                    project.path(),
                    String.join(", ", project.tags()),
                    project.docs().isEmpty() ? "" : project.docs().size() + " pages of docs"))
            .toList();
    var lead =
        "Libraries and tools I build in the open. Their documentation lives in their repositories.";
    return SiteRoute.of(
            "/projects/",
            shell.page(
                "/projects/",
                "Projects",
                lead,
                new Listing.Page(opening("Projects", lead), new Listing(entries))))
        .withSearch(search("Projects", "Pages", lead));
  }

  private Reading.@Nullable Index index(Project project, String current) {
    if (project.docs().isEmpty()) {
      return null;
    }
    var links = new ArrayList<>(project.pages().stream().map(project::link).toList());
    if (benches.containsKey(project.slug())) {
      links.add(1, new Link(project.path() + DEMO, "Interactive lab"));
    }
    if (!project.surface().packages().isEmpty()) {
      links.add(new Link(PublicTypes.path(project), "Public types"));
    }
    return new Reading.Index(project.title() + " pages", links, current);
  }

  private SiteRoute project(Project project) {
    var title =
        fragment(
            opening(project.title(), project.description())
                .transitionKey(Shell.heading(project.path())),
            actions(project),
            Facts.of(project));
    var reading = reading(project, project.overview(), title);
    return SiteRoute.of(
            project.path(),
            shell.page(
                project.path(), project.title(), project.description(), source(project), reading))
        .withSearch(search(project.title(), "Projects", project.description()));
  }

  /// Where to go first from the page of `project`.
  private IntoElement actions(Project project) {
    var links = new ArrayList<TagElement>();
    if (benches.containsKey(project.slug())) {
      links.add(a(project.path() + DEMO, "Try it in your browser").attr("class", "first"));
    }
    if (project.slug().equals(WEBSITE)) {
      links.add(a(SEARCH + "/", SEARCH_TITLE).attr("class", "first"));
    }
    if (!project.surface().packages().isEmpty()) {
      links.add(a(PublicTypes.path(project), "Public types"));
    }
    if (!project.docs().isEmpty()) {
      var start = project.docs().getFirst();
      links.add(a(project.path(start), start.title()));
    }
    return links.isEmpty() ? empty() : new Actions(links);
  }

  static Shell.Revision revision(Project.Revision revision, @Nullable String url) {
    return new Shell.Revision(revision.commit(), Look.DAY.format(revision.date()), url);
  }

  /// What the pages of `project` were made from: its own commit, when it has one.
  private Shell.Revision source(Project project) {
    var revision = project.revision();
    return revision == null
        ? revision(library.revision(), null)
        : revision(revision, project.commitUrl());
  }

  /// A page of the documentation of `project` between the others.
  private Reading reading(Project project, Project.Doc page, IntoElement title) {
    return new Reading(
        title,
        index(project, project.path(page)),
        markdown(project, page),
        fragment(nearby(project.path(page)), pager(project, page)));
  }

  private SiteRoute doc(Project project, Project.Doc doc) {
    var path = project.path(doc);
    var reading = reading(project, doc, opening(doc.title(), null));
    return SiteRoute.of(
            path,
            shell.page(
                path,
                doc.title() + " | " + project.title(),
                doc.title() + ", from the documentation of " + project.title() + ".",
                source(project),
                reading))
        .withSearch(search(doc.title(), project.title(), null));
  }

  private SiteRoute types(Project project) {
    var types = surfaces.get(project.slug());
    var commit = Objects.requireNonNull(project.revision()).commit();
    var lead =
        "The "
            + types.count()
            + " public types of "
            + project.title()
            + " at commit "
            + commit
            + ". The Java compiler read them from the code when this site was built.";
    var path = PublicTypes.path(project);
    var reading =
        new Reading(opening("Public types", lead), index(project, path), types.content(), null);
    return SiteRoute.of(
            path,
            shell.page(path, "Public types | " + project.title(), lead, source(project), reading))
        .withSearch(search("Public types", project.title(), lead));
  }

  private IntoElement nearby(String path) {
    var related =
        findings == null ? List.<Related>of() : findings.related().getOrDefault(path, List.of());
    return related.isEmpty() ? empty() : new Nearby(related);
  }

  /// Links to the pages before and after `page` of `project`.
  private static IntoElement pager(Project project, Project.Doc page) {
    if (project.docs().isEmpty()) {
      return empty();
    }
    var pages = project.pages();
    var at = pages.indexOf(page);
    var pager =
        DocPager.of()
            .label(project.title() + " documentation navigation")
            .scopeStyles(
                scope -> scope.part(DocPager.CARD, card -> card.minInlineSize(CssLength.zero())))
            .linkContent(destination -> {
              var number = at + (destination.next() ? 2 : 0);
              var direction = destination.next() ? "Next →" : "← Previous";
              return fragment(
                  span(direction + " · " + number + " of " + pages.size())
                      .fontFamily(Tokens.FONT_MONO)
                      .fontSize(Tokens.FONT_SIZE_XS)
                      .textColor(Tokens.TEXT_MUTED),
                  span(destination.link().label())
                      .textColor(Tokens.ACCENT_PRIMARY)
                      .fontWeight(600));
            });
    if (at > 0) {
      pager.previous(project.link(pages.get(at - 1)));
    }
    if (at + 1 < pages.size()) {
      pager.next(project.link(pages.get(at + 1)));
    }
    return div(pager).mt(rem(4));
  }

  private SiteRoute blog() {
    var lead = "What I build, and what breaks along the way.";
    return SiteRoute.of(
            "/blog/",
            shell.page(
                "/blog/",
                "Writing",
                lead,
                new Listing.Page(
                    opening("Writing", lead),
                    new Listing(library.posts().stream().map(Pages::entry).toList()))))
        .withSearch(search("Writing", "Pages", lead));
  }

  private SiteRoute post(Post post) {
    var title =
        fragment(
            opening(post.title(), post.description()).transitionKey(Shell.heading(post.path())),
            p(Look.DAY.format(post.date()) + ", " + post.minutes() + " min read")
                .mt(rem(1))
                .typography(Look.LABEL)
                .textColor(Tokens.TEXT_MUTED));
    var reading =
        new Reading(
            title,
            null,
            markdown(
                post.source(),
                UnaryOperator.identity(),
                code -> new Code(code.language(), code.code(), null)),
            null);
    var body =
        post.slug().equals(VERIFICATION)
            ? Documents.fragment(
                reading,
                new Section(Heading.of(2, "Try the loop").id(LOOP).outline(LOOP), text(REHEARSAL)),
                new Loop(Rehearsal.all()))
            : reading;
    return SiteRoute.of(
            post.path(), shell.page(post.path(), post.title(), post.description(), body))
        .withSearch(search(post.title(), "Writing", post.description()));
  }

  private SiteRoute search() {
    var path = SEARCH + "/";
    var heading = labHeader(path, SEARCH_TITLE, LUCENE, null);
    return SiteRoute.of(
            path,
            shell.page(
                path,
                SEARCH_TITLE,
                LUCENE,
                findings == null
                    ? heading
                    : Documents.fragment(heading, Trial.lucene(labs, findings.index()))))
        .withSearch(search(SEARCH_TITLE, "Pages", "See why each result is there"));
  }

  private SiteRoute notFound() {
    var body =
        new Listing.Page(
            opening("Page not found", "This link no longer leads to a page."),
            p(
                    a("/", "Go to the front page"),
                    text(" or "),
                    a(SEARCH + "/", "search this site"),
                    text("."))
                .mt(rem(1)));
    return SiteRoute.notFound(
        shell.page("/404", "Page not found", "No page is wired to this address.", body));
  }
}
