package dev.nthings.site;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.rem;

import dev.nthings.site.content.Library;
import dev.nthings.site.content.Post;
import dev.nthings.site.content.Project;
import dev.nthings.site.design.Look;
import dev.nthings.site.diagram.Diagram;
import dev.nthings.site.ecosystem.Rehearsal;
import dev.nthings.site.examples.Card;
import dev.nthings.site.examples.Mark;
import dev.nthings.site.ui.Actions;
import dev.nthings.site.ui.Article;
import dev.nthings.site.ui.Board;
import dev.nthings.site.ui.Code;
import dev.nthings.site.ui.Facts;
import dev.nthings.site.ui.Listing;
import dev.nthings.site.ui.Loop;
import dev.nthings.site.ui.Pulse;
import dev.nthings.site.ui.Reading;
import dev.nthings.site.ui.Section;
import dev.nthings.site.ui.Shell;
import dev.nthings.site.ui.Symbols;
import dev.nthings.site.ui.Trial;
import dev.nthings.tessera.compiler.SearchMetadata;
import dev.nthings.tessera.compiler.SiteRoute;
import dev.nthings.tessera.components.DocPager;
import dev.nthings.tessera.components.Heading;
import dev.nthings.tessera.components.Link;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.TransitionKey;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.TextWrap;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.markdown.Fence;
import dev.nthings.tessera.markdown.Markdown;
import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/// Every page of the site.
final class Pages {
  static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM uuuu", Locale.ENGLISH);

  private static final ElementRef BENCH = ElementRef.page("bench");

  private static final String TAGLINE = "Experiments, thoughts, and anything in between.";

  private static final String ADF4J = "/projects/adf4j/";
  private static final String DEMO = ADF4J + "demo/";
  private static final String OTLP4J = "/projects/otlp4j/";

  /// Where a library can be tried, by the page of its project.
  private static final Map<String, String> BENCHES = Map.of(ADF4J, DEMO, OTLP4J, OTLP4J + "demo/");

  private static final String GATEWAY =
      "A gateway stands between services and the backend for their telemetry. This one is the real"
          + " otlp4j with its queues, timers and threads, compiled from Java to WebAssembly. Send it"
          + " traces, change what it keeps, and take its backend away: it holds on to what it"
          + " accepted until the backend is there again.";
  private static final String TRIAL =
      "A Confluence page is a tree of nodes. For the one you pick, the bench shows the Markdown"
          + " adf4j writes, the Java that builds it and its JSON. The library itself runs in the"
          + " page, compiled from Java to WebAssembly.";

  /// The post that a small ecosystem goes with.
  private static final String VERIFICATION = "code-is-cheap-verification-is-not";

  private static final ElementRef LOOP = ElementRef.page("try-the-loop");
  private static final String REHEARSAL =
      "This is not Atacama or the server of the post, but a small model made for this page: a"
          + " server, two apps, a bank, a customer and a directory. Put a defect in the server. Its"
          + " own checks still pass, and only the complete flow shows what is wrong. Every case ran"
          + " when this site was built, and the page shows what it recorded.";

  private final Library library;
  private final Shell shell;

  private final Trial.Labs labs;

  Pages(Library library, Shell shell, Trial.Labs labs) {
    this.library = library;
    this.shell = shell;
    this.labs = labs;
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
    }
    routes.add(adf4j());
    routes.add(otlp4j());
    routes.add(blog());
    library.posts().forEach(post -> routes.add(post(post)));
    routes.add(About.route(shell));
    routes.add(notFound());
    return routes;
  }

  /// The Markdown of a page of `project`, with the names in its compiled examples.
  private static DocumentContent markdown(Project project, Project.Doc doc) {
    var symbols = new LinkedHashMap<Card, Symbols.Symbol>();
    var text =
        markdown(
            project.slug() + "/" + doc.file(),
            doc.body(),
            within(project),
            code -> {
              var marks = project.examples().marks(doc.file(), doc.line() - 1 + code.line());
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
  private static Code.Compiled compiled(
      Project project, Project.Doc doc, List<Mark> marks, Map<Card, Symbols.Symbol> symbols) {
    var names = new ArrayList<Code.Name>();
    for (var mark : marks) {
      var known = symbols.get(mark.card());
      var symbol = known == null ? symbol(project, doc, mark.card(), symbols.size() + 1) : known;
      symbols.put(mark.card(), symbol);
      names.add(new Code.Name(mark.start(), mark.end(), symbol, known == null));
    }
    var commit = Objects.requireNonNull(project.revision()).commit();
    return new Code.Compiled(names, commit, project.repository() + "/commit/" + commit);
  }

  /// A name leads to the page that explains it, unless the reader is there, or to its declaration.
  private static Symbols.Symbol symbol(Project project, Project.Doc doc, Card card, int number) {
    var ref = ElementRef.page("name-" + number);
    for (var guide : project.docs()) {
      if (card.guide() != null
          && !guide.equals(doc)
          && card.guide().startsWith(guide.file() + ".md")) {
        return new Symbols.Symbol(
            ref, card, within(project).apply(card.guide()), "Explained in " + guide.title());
      }
    }
    var reference = card.reference();
    return reference == null
        ? new Symbols.Symbol(ref, card, null, null)
        : new Symbols.Symbol(ref, card, reference.url(), reference.label());
  }

  /// The Markdown of a page. `resolver` maps the destinations of its links, and `code` renders its
  /// code samples.
  private static DocumentContent markdown(
      String name,
      String text,
      UnaryOperator<String> resolver,
      Function<Fence, ? extends DocumentContent> code) {
    return new Article(
        Markdown.of()
            .withHeadingPermalinks()
            .withSmartPunctuation()
            .withUrlResolver(resolver)
            .withCode(code)
            .withFence("mermaid", fence -> Diagram.of(name, fence.code()))
            .parse(name, text)
            .body());
  }

  /// Links between the files of one project's documentation, as links between its pages. A file
  /// that is not a page is linked where it lives, in the repository at the published revision.
  private static UnaryOperator<String> within(Project project) {
    var pages = project.docs().stream().map(doc -> doc.file() + ".md").collect(Collectors.toSet());
    return url -> {
      if (url.matches("(?i)[a-z][a-z0-9+.-]*:.*|#.*|/.*")) {
        return url;
      }
      var target = URI.create("docs/").resolve(url).normalize();
      var file = target.getPath().replaceFirst("^docs/", "");
      var fragment = target.getFragment() == null ? "" : "#" + target.getRawFragment();
      if (file.equals("project.md")) {
        return project.path() + fragment;
      }
      if (pages.contains(file)) {
        return project.path() + file.substring(0, file.length() - 3) + "/" + fragment;
      }
      if (file.startsWith("assets/")) {
        return "/content/" + project.slug() + "/" + file;
      }
      var revision = project.revision();
      return revision == null
          ? url
          : project.repository() + "/blob/" + revision.commit() + "/" + target.normalize();
    };
  }

  private static SearchMetadata search(
      String title, String category, @Nullable String description) {
    var search = SearchMetadata.of(title).category(category);
    return description == null ? search : search.description(description);
  }

  private static TagElement opening(String title, @Nullable String lead) {
    var opening =
        hgroup(
            h1(title)
                .fontSize(CssLength.fluid(rem(2.125), CssLength.dvw(4.5), rem(3.25)))
                .fontStretch(122)
                .fontWeight(740));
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
    var parts =
        library.projects().stream()
            .filter(project -> project.revision() != null)
            .map(p -> new Board.Part(p.title(), p.description(), p.path(), attempt(p)))
            .toList();
    var marking =
        fragment(
            p(TAGLINE).mt(rem(1.25)).fontSize(rem(1.25)).lineHeight(1.4).maxInlineSize(rem(24)),
            p(text("Thiago Moura, software "), del("stuff"), text(" engineer"))
                .mt(rem(0.5))
                .textColor(Tokens.TEXT_MUTED));
    var board =
        new Board(
            marking,
            List.of("Agentic AI", "Observability", "Cloud-native applications"),
            parts,
            List.of(
                new Board.Part("Blog", "What breaks and why", "/blog/", null),
                new Board.Part("About", "Who is behind it", "/about/", null)),
            Pulse.of(library.projects(), LocalDate.now()));
    var body =
        Documents.fragment(
            board,
            new Section(
                h2("Run adf4j in your browser").id(BENCH),
                fragment(text(TRIAL + " "), a(DEMO, "Open a page of your own"), text(" in it."))),
            Trial.adf4j(labs, false),
            new Listing.Page(
                empty(),
                new Listing(
                    "Writing",
                    "/blog/",
                    "All posts",
                    rem(27),
                    library.posts().stream().map(Pages::entry).toList())));
    return SiteRoute.of("/", shell.page("/", "", TAGLINE, body))
        .withSearch(search("Home", "Pages", TAGLINE));
  }

  private SiteRoute adf4j() {
    return bench(DEMO, "adf4j on the bench", TRIAL, Trial.adf4j(labs, true));
  }

  private SiteRoute otlp4j() {
    return bench(BENCHES.get(OTLP4J), "otlp4j on the bench", GATEWAY, Trial.otlp4j(labs));
  }

  private SiteRoute bench(String path, String title, String about, Trial trial) {
    var body = Documents.fragment(new Section(opening(title, null), text(about)), trial);
    return SiteRoute.of(path, shell.page(path, title, about, body))
        .withSearch(search(title, "Projects", "Try the library in the browser"));
  }

  /// The link from the front page to where `project` can be tried, which is there for adf4j.
  private static @Nullable TagElement attempt(Project project) {
    var bench = BENCHES.get(project.path());
    return bench == null
        ? null
        : project.path().equals(ADF4J)
            ? a(BENCH, "Try it in your browser")
            : a(bench, "Try it in your browser");
  }

  private static Listing.Entry entry(Post post) {
    return new Listing.Entry(
        post.title(),
        post.description(),
        post.path(),
        DAY.format(post.date()),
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
                new Listing.Page(
                    opening("Projects", lead), new Listing(null, null, null, rem(15), entries))))
        .withSearch(search("Projects", "Pages", lead));
  }

  private static Reading.@Nullable Index index(Project project, String current) {
    if (project.docs().isEmpty()) {
      return null;
    }
    var links = new ArrayList<Link>();
    links.add(new Link(project.path(), "Overview"));
    var bench = BENCHES.get(project.path());
    if (bench != null) {
      links.add(new Link(bench, "On the bench"));
    }
    project.docs().forEach(doc -> links.add(new Link(project.path(doc), doc.title())));
    if (!project.surface().packages().isEmpty()) {
      links.add(new Link(PublicTypes.path(project), "Public types"));
    }
    return new Reading.Index(project.title() + " pages", links, current);
  }

  private SiteRoute project(Project project) {
    var title =
        fragment(
            project.revision() == null
                ? opening(project.title(), project.description())
                : opening(project.title(), project.description())
                    .transitionKey(TransitionKey.of("part-" + project.title())),
            actions(project),
            Facts.of(project));
    var reading =
        new Reading(
            title,
            index(project, project.path()),
            markdown(project, project.overview()),
            pager(project, 0));
    return SiteRoute.of(
            project.path(),
            shell.page(
                project.path(), project.title(), project.description(), source(project), reading))
        .withSearch(search(project.title(), "Projects", project.description()));
  }

  /// Where to go first from the page of `project`.
  private static IntoElement actions(Project project) {
    var links = new ArrayList<TagElement>();
    var bench = BENCHES.get(project.path());
    if (bench != null) {
      links.add(a(bench, "Try it in your browser").attr("class", "first"));
    }
    if (!project.docs().isEmpty()) {
      var start = project.docs().getFirst();
      links.add(a(project.path(start), start.title()));
    }
    return links.isEmpty() ? empty() : new Actions(links);
  }

  static Shell.Revision revision(Project.Revision revision, @Nullable String url) {
    return new Shell.Revision(revision.commit(), DAY.format(revision.date()), url);
  }

  /// What the pages of `project` were made from: its own commit, when it has one.
  private Shell.Revision source(Project project) {
    var revision = project.revision();
    return revision == null
        ? revision(library.revision(), null)
        : revision(revision, project.repository() + "/commit/" + revision.commit());
  }

  private SiteRoute doc(Project project, Project.Doc doc) {
    var path = project.path(doc);
    var reading =
        new Reading(
            opening(doc.title(), null),
            index(project, path),
            markdown(project, doc),
            pager(project, project.docs().indexOf(doc) + 1));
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
    var types = new PublicTypes(project, within(project));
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

  /// Links to the pages around page `at` of `project`, where 0 is its overview.
  private static @Nullable IntoElement pager(Project project, int at) {
    if (project.docs().isEmpty()) {
      return null;
    }
    var pager = DocPager.of();
    if (at == 1) {
      pager.previous(new Link(project.path(), "Overview"));
    } else if (at > 1) {
      var doc = project.docs().get(at - 2);
      pager.previous(new Link(project.path(doc), doc.title()));
    }
    if (at < project.docs().size()) {
      var doc = project.docs().get(at);
      pager.next(new Link(project.path(doc), doc.title()));
    }
    return div(pager).mt(rem(4));
  }

  private SiteRoute blog() {
    var lead = "What I build, and what breaks along the way.";
    return SiteRoute.of(
            "/blog/",
            shell.page(
                "/blog/",
                "Blog",
                lead,
                new Listing.Page(
                    opening("Blog", lead),
                    new Listing(
                        null,
                        null,
                        null,
                        rem(27),
                        library.posts().stream().map(Pages::entry).toList()))))
        .withSearch(search("Blog", "Pages", lead));
  }

  private SiteRoute post(Post post) {
    var title =
        fragment(
            opening(post.title(), post.description()),
            p(DAY.format(post.date()) + ", " + post.minutes() + " min read")
                .mt(rem(1))
                .styles(Look.label())
                .textColor(Tokens.TEXT_MUTED));
    var reading =
        new Reading(
            title,
            null,
            markdown(
                "blog/" + post.slug(),
                post.body(),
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
        .withSearch(search(post.title(), "Blog", post.description()));
  }

  private SiteRoute notFound() {
    var body =
        new Listing.Page(
            opening("Not connected", "No page is wired to this address."),
            p(a("/", "Go to the front page"), text(" or use the search above.")).mt(rem(1)));
    return SiteRoute.notFound(
        shell.page("/404", "Not connected", "No page is wired to this address.", body));
  }
}
