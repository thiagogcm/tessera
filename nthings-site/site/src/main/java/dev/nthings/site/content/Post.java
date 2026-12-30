package dev.nthings.site.content;

import java.time.LocalDate;

/// A blog post.
public record Post(
    String slug, String title, String description, LocalDate date, MarkdownSource source) {

  public String path() {
    return "/blog/" + slug + "/";
  }

  /// The reading time in minutes at 220 words a minute, code included.
  public int minutes() {
    return Math.max(1, Math.round(source.text().strip().split("\\s+").length / 220f));
  }
}
