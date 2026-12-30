package dev.nthings.tessera.showcase;

import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.document.components.DocLayout;
import java.util.List;

/// Showcase route: nav metadata, search-indexed demo sections, and body.
record Page(
    String path,
    String navLabel,
    String title,
    String summary,
    List<Demo> demos,
    DocumentContent body) {

  /// A page whose body lays the demos out beside a scroll-spy table of contents.
  static Page ofDemos(String path, String navLabel, String title, String summary, Demo... demos) {
    var sections = List.of(demos);
    return new Page(
        path,
        navLabel,
        title,
        summary,
        sections,
        DocLayout.of().scopeId("examples").children(sections));
  }

  /// Fragment link to a demo section, by its page-level id.
  String sectionHref(Demo demo) {
    return path + "#" + demo.id();
  }
}
