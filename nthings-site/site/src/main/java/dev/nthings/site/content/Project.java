package dev.nthings.site.content;

import dev.nthings.site.examples.Card;
import dev.nthings.site.examples.Examples;
import dev.nthings.site.examples.Surface;
import dev.nthings.tessera.components.Link;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/// A project with its own page, the pages of its documentation in reading order, the days of its
/// commits, the compiled examples of the documentation and the types that it offers.
public record Project(
    String slug,
    String title,
    String description,
    List<String> tags,
    @Nullable URI repository,
    @Nullable URI website,
    @Nullable Revision revision,
    Doc overview,
    List<Doc> docs,
    List<LocalDate> commits,
    Examples examples,
    Surface surface) {

  /// The commit the documentation was read from.
  public record Revision(String commit, LocalDate date) {}

  /// One page of the documentation. `file` is its path in the docs directory without `.md`. A line
  /// of `body` has the number that it has in that file.
  public record Doc(String file, String title, String body) {}

  public String path() {
    return "/projects/" + slug + "/";
  }

  public String path(Doc page) {
    return page.equals(overview) ? path() : path() + page.file() + "/";
  }

  /// The overview and the pages after it.
  public List<Doc> pages() {
    return Stream.concat(Stream.of(overview), docs.stream()).toList();
  }

  public Link link(Doc page) {
    return new Link(path(page), page.equals(overview) ? "Overview" : page.title());
  }

  /// The page that explains what `card` describes, if there is one.
  public Optional<Doc> guide(Card card) {
    var guide = card.guide();
    return docs.stream()
        .filter(doc -> guide != null && guide.startsWith(doc.file() + ".md"))
        .findFirst();
  }

  /// The address of the commit the documentation was read from.
  public @Nullable String commitUrl() {
    return revision == null ? null : repository + "/commit/" + revision.commit();
  }

  /// The address of the files of `repository` at `revision`.
  static String files(Object repository, Revision revision) {
    return repository + "/blob/" + revision.commit() + "/";
  }

  /// A link between two files of the documentation, as a link between their pages. A file that is
  /// not a page is linked where it lives, in the repository at the published revision.
  public String href(String url) {
    if (url.matches("(?i)[a-z][a-z0-9+.-]*:.*|#.*|/.*")) {
      return url;
    }
    var target = URI.create(Sources.DOCS).resolve(url).normalize();
    var file = target.getPath();
    var fragment = target.getFragment() == null ? "" : "#" + target.getRawFragment();
    for (var page : pages()) {
      if (file.equals(Sources.DOCS + page.file() + ".md")) {
        return path(page) + fragment;
      }
    }
    if (file.startsWith(Sources.DOCS + "assets/")) {
      return "/content/" + slug + "/" + file.substring(Sources.DOCS.length());
    }
    return revision == null ? url : files(repository, revision) + target;
  }
}
