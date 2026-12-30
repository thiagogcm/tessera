package dev.nthings.site.content;

import dev.nthings.site.examples.Example;
import dev.nthings.site.examples.Examples;
import dev.nthings.site.examples.Surface;
import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.diagnostic.ContentOrigin;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.markdown.FrontMatter;
import dev.nthings.tessera.markdown.Markdown;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Gatherers;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/// Everything the site publishes. Projects keep their own documentation, so a page here is changed
/// in the repository it documents. Missing or invalid metadata fails the build. `about` is the
/// Markdown about the author, and `revision` the commit of the site itself.
public record Library(
    List<Project> projects,
    List<Post> posts,
    MarkdownSource about,
    List<Asset> assets,
    Project.Revision revision) {

  private static final Pattern FRONT_MATTER =
      Pattern.compile("\\A---\\R(.*?)\\R---\\R*", Pattern.DOTALL);
  private static final Pattern GUIDE = Pattern.compile("\\]\\(([^):]+\\.md(?:#[^)]*)?)\\)");
  private static final Pattern TYPE = Pattern.compile("`([A-Z]\\w*(?:\\.[A-Z]\\w*)*)(?:<[^`]*>)?`");

  private static final String API_MAP = "public-api.md";

  /// The info string of an example that shows what Java rejects.
  private static final String MISTAKES = "java does-not-compile";

  private static final Pattern TITLE = Pattern.compile("(?m)\\A#\\s+(.+?)\\s*#*\\s*$\\R*");

  /// Metadata and text of one Markdown file.
  private record Source(
      ContentOrigin origin, String name, FrontMatter meta, String text, String body) {
    static Source of(ContentOrigin origin, String name, String text) {
      var found = FRONT_MATTER.matcher(text);
      return found.find()
          ? new Source(
              origin, name, FrontMatter.parse(found.group(1)), text, text.substring(found.end()))
          : new Source(origin, name, FrontMatter.NONE, text, text);
    }

    String required(String key) {
      return meta.value(key)
          .filter(value -> !value.isBlank())
          .orElseThrow(() -> new IllegalStateException(name + ": front matter needs " + key));
    }

    @Nullable URI link(String key) {
      return meta.value(key).map(URI::create).orElse(null);
    }

    /// The title from the front matter, or else the leading heading.
    Optional<String> title() {
      var heading = TITLE.matcher(body);
      return meta.value("title")
          .or(() ->
              heading.find() ? Optional.of(heading.group(1).replace("`", "")) : Optional.empty());
    }

    /// This file as a page called `title`, with empty lines in place of its front matter and
    /// leading heading.
    Project.Doc page(String file, String title) {
      return new Project.Doc(file, title, markdown(TITLE.matcher(body).replaceFirst("")));
    }

    MarkdownSource markdown(String rest) {
      var above = text.substring(0, text.length() - rest.length());
      return new MarkdownSource(origin, name, above.replaceAll(".+", "") + rest);
    }
  }

  /// What one repository adds to the site.
  private record Part(Project project, List<Post> posts, List<Asset> assets) {}

  /// Reads the site's own `content` directory and the projects its `sources.yaml` names. `cache`
  /// and `local` say where the project clones are, see [Sources].
  public static Library read(Path content, Path cache, @Nullable Path local) throws IOException {
    var site = ContentOrigin.named("nthings.dev");
    var settings = FrontMatter.parse(Files.readString(content.resolve("sources.yaml")));
    var branch = settings.value("branch").orElseThrow();
    var sources = new Sources(cache, local);
    // The code of a project takes seconds to compile, so the projects do not wait for each other.
    var parts =
        settings.list("sources").stream()
            .gather(
                Gatherers.mapConcurrent(
                    4, repository -> part(sources.read(repository, branch), content)))
            .toList();
    var projects = new ArrayList<>(parts.stream().map(Part::project).toList());
    var posts = new ArrayList<>(parts.stream().flatMap(part -> part.posts().stream()).toList());
    try (var files = Files.list(content.resolve("projects"))) {
      for (var file : files.sorted().toList()) {
        var source = Source.of(site, file.toString(), Files.readString(file));
        projects.add(
            new Project(
                stem(file.getFileName().toString()),
                source.required("title"),
                source.required("description"),
                source.meta().list("tags"),
                source.link("repository"),
                source.link("website"),
                null,
                source.page("project", source.required("title")),
                List.of(),
                List.of(),
                Examples.NONE,
                Surface.NONE));
      }
    }
    try (var files = Files.list(content.resolve("blog"))) {
      for (var file : files.toList()) {
        var name = file.getFileName().toString();
        posts.add(post(stem(name), Source.of(site, file.toString(), Files.readString(file))));
      }
    }
    posts.sort(Comparator.comparing(Post::date).reversed());
    return new Library(
        List.copyOf(projects),
        List.copyOf(posts),
        new MarkdownSource(
            site,
            content.resolve("about.md").toString(),
            Files.readString(content.resolve("about.md"))),
        parts.stream().flatMap(part -> part.assets().stream()).toList(),
        Sources.revision(content, "HEAD"));
  }

  private static Part part(Sources.Tree tree, Path content) {
    var repository = tree.name();
    var origin = ContentOrigin.named(tree.repository());
    var meta =
        tree.files().containsKey("nthings.meta.yaml")
            ? FrontMatter.parse(tree.text("nthings.meta.yaml"))
            : FrontMatter.NONE;
    var slug = meta.value("slug").orElse(repository);
    var excluded =
        meta.list("exclude").stream()
            .map(pattern -> FileSystems.getDefault().getPathMatcher("glob:" + pattern))
            .toList();
    var order = meta.list("pageOrder").stream().map(Library::stem).toList();

    var posts = new ArrayList<Post>();
    var assets = new ArrayList<Asset>();
    var docs = new ArrayList<Project.Doc>();
    for (var file : tree.files().keySet()) {
      var path = Path.of(file);
      if (file.startsWith("assets/")) {
        assets.add(Asset.of("/content/" + slug + "/" + file, tree.files().get(file)));
      }
      if (!file.endsWith(".md")
          || path.getFileName().toString().startsWith("_")
          || excluded.stream().anyMatch(pattern -> pattern.matches(path))
          || file.equals("project.md")) {
        continue;
      }
      var source = Source.of(origin, repository + "/docs/" + file, tree.text(file));
      if (file.startsWith("posts/")) {
        var name =
            source
                .meta()
                .value("slug")
                .orElse(repository + "-" + stem(path.getFileName().toString()));
        posts.add(post(name, source));
        continue;
      }
      var title =
          source
              .title()
              .orElseThrow(() -> new IllegalStateException(source.name() + " has no title"));
      docs.add(source.page(stem(file), shorten(title, slug)));
    }
    // Pages the project does not order follow the ordered ones by title.
    docs.sort(
        Comparator.<Project.Doc>comparingInt(doc ->
                order.contains(doc.file())
                    ? order.indexOf(doc.file())
                    : doc.file().equals("getting-started") ? -1 : order.size())
            .thenComparing(Project.Doc::title));

    var page = Source.of(origin, repository + "/docs/project.md", tree.text("project.md"));
    var overview = page.page("project", page.required("title"));
    var guides = guides(tree);
    var files = Project.files(tree.repository(), tree.revision());
    var project =
        new Project(
            slug,
            page.required("title"),
            page.required("description"),
            page.meta().list("tags"),
            URI.create(tree.repository()),
            page.link("website"),
            tree.revision(),
            overview,
            List.copyOf(docs),
            tree.commits(),
            examples(
                tree,
                content.resolve("examples/" + slug + ".java"),
                Stream.concat(Stream.of(overview), docs.stream()),
                guides,
                files),
            Surface.of(tree.code(), guides, files));
    return new Part(project, posts, assets);
  }

  /// The compiled examples in `pages`, which need the names in the file `surroundings` for it.
  private static Examples examples(
      Sources.Tree tree,
      Path surroundings,
      Stream<Project.Doc> pages,
      Map<String, String> guides,
      String files) {
    if (!Files.exists(surroundings)) {
      return Examples.NONE;
    }
    var examples = new ArrayList<Example>();
    pages.forEach(doc ->
        doc.source()
            .render(
                Markdown.of()
                    .withCode(code -> {
                      if (code.info().equals("java") || code.info().equals(MISTAKES)) {
                        var compiles = !code.info().equals(MISTAKES);
                        examples.add(new Example(doc.file(), code.line(), code.code(), compiles));
                      }
                      return Documents.fragment();
                    })));
    try {
      return Examples.compile(
          tree.name() + "/docs",
          examples,
          tree.code(),
          new Examples.Surroundings(surroundings, Files.readString(surroundings)),
          guides,
          files);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /// The page that explains each type, from the tables of an API map: a row names types in code and
  /// links to one page.
  private static Map<String, String> guides(Sources.Tree tree) {
    var guides = new HashMap<String, String>();
    if (!tree.files().containsKey(API_MAP)) {
      return guides;
    }
    tree.text(API_MAP)
        .lines()
        .filter(line -> line.startsWith("|"))
        .forEach(row -> {
          var pages = GUIDE.matcher(row).results().map(link -> link.group(1)).distinct().toList();
          if (pages.size() == 1) {
            TYPE.matcher(row)
                .results()
                .forEach(type -> guides.putIfAbsent(type.group(1), pages.getFirst()));
          }
        });
    return guides;
  }

  private static Post post(String slug, Source source) {
    return new Post(
        slug,
        source.required("title"),
        source.required("description"),
        LocalDate.parse(source.required("pubDate")),
        source.markdown(source.body()));
  }

  /// A documentation title without the project's own name, as in `adf4j: Reference`.
  private static String shorten(String title, String slug) {
    return title.replaceFirst("(?i)^" + Pattern.quote(slug) + "\\s*[-\u2014:|/]\\s*", "");
  }

  private static String stem(String file) {
    return file.endsWith(".md") ? file.substring(0, file.length() - 3) : file;
  }
}
