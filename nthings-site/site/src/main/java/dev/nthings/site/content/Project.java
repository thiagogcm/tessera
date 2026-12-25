package dev.nthings.site.content;

import dev.nthings.site.examples.Examples;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// A project with its own page, the pages of its documentation in reading order, the days of its
/// commits and the compiled examples of the documentation.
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
    Examples examples) {

  /// The commit the documentation was read from.
  public record Revision(String commit, LocalDate date) {}

  /// One page of the documentation. `file` is its path in the docs directory without `.md`, and
  /// `line` the line of that file on which `body` starts.
  public record Doc(String file, String title, String body, int line) {}

  public String path() {
    return "/projects/" + slug + "/";
  }

  public String path(Doc doc) {
    return path() + doc.file() + "/";
  }
}
