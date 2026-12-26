package dev.nthings.site;

import dev.nthings.site.content.Library;
import dev.nthings.site.content.Project;
import dev.nthings.site.lab.adf.JsonText;
import dev.nthings.site.lab.search.Entry;
import dev.nthings.site.lab.search.Entry.Kind;
import dev.nthings.tessera.compiler.CompiledSite;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/// What the search page finds: every section of the other pages, and every public type.
final class Entries {
  private Entries() {}

  static List<Entry> of(Library library, CompiledSite site) {
    var entries = new ArrayList<Entry>();
    var index = JsonText.of(site.searchIndexJson());
    for (var number = 0; index.source("/" + number) != null; number++) {
      var at = "/" + number;
      var path = string(index, at + "/path");
      // The types are entries of their own.
      if (path.endsWith("/types") || path.equals(Pages.SEARCH)) {
        continue;
      }
      var kind =
          path.startsWith("/projects/")
              ? Kind.DOCS
              : path.startsWith("/blog/") ? Kind.POST : Kind.PAGE;
      var title = string(index, at + "/title");
      var url = string(index, at + "/url");
      var place = string(index, at + "/category");
      entries.add(new Entry(kind, title, url, place, string(index, at + "/text")));
      var page = place.equals("Projects") || kind != Kind.DOCS ? title : place + ", " + title;
      for (var i = 0; index.source(at + "/headings/" + i) != null; i++) {
        var heading = at + "/headings/" + i;
        entries.add(
            new Entry(
                kind,
                string(index, heading + "/title"),
                url + "#" + string(index, heading + "/id"),
                page,
                string(index, heading + "/text")));
      }
    }
    for (var project : library.projects()) {
      entries.addAll(new PublicTypes(project).entries());
    }
    return List.copyOf(entries);
  }

  /// Those of `entries` that are in the documentation of `project`.
  static List<Entry> docs(List<Entry> entries, Project project) {
    return entries.stream()
        .filter(entry -> entry.kind() == Kind.DOCS && entry.url().startsWith(project.path()))
        .toList();
  }

  private static String string(JsonText json, String pointer) {
    return Objects.requireNonNull(json.string(pointer), pointer);
  }
}
