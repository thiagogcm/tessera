package dev.nthings.site.content;

import java.time.LocalDate;

/// A blog post.
public record Post(String slug, String title, String description, LocalDate date, String body) {

  public String path() {
    return "/blog/" + slug + "/";
  }

  /// The reading time in minutes at 220 words a minute, code included.
  public int minutes() {
    return Math.max(1, Math.round(body.split("\\s+").length / 220f));
  }
}
