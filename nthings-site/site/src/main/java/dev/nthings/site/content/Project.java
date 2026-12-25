package dev.nthings.site.content;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// A project with its own page, the pages of its documentation in reading order, and the days of
/// its commits.
public record Project(
    String slug,
    String title,
    String description,
    List<String> tags,
    @Nullable URI repository,
    @Nullable URI website,
    @Nullable Revision revision,
    String body,
    List<Doc> docs,
    List<LocalDate> commits) {

  /// The commit the documentation was read from.
  public record Revision(String commit, LocalDate date) {}

  /// One page of the documentation. `file` is its path in the docs directory without `.md`.
  public record Doc(String file, String title, String body) {}

  public String path() {
    return "/projects/" + slug + "/";
  }

  public String path(Doc doc) {
    return path() + doc.file() + "/";
  }
}
