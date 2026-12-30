package dev.nthings.tessera.internal.site;

import dev.nthings.tessera.internal.engine.LinkedNode;
import dev.nthings.tessera.internal.page.PageHeading;
import dev.nthings.tessera.internal.page.PreparedPage;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/// Partitions prose in document order at each resolved outline anchor.
final class SearchText {
  private static final Set<String> SKIP =
      Set.of(
          "nav",
          "dialog",
          "script",
          "style",
          "template",
          "pre",
          "svg",
          "button",
          "search",
          "select",
          "textarea",
          "footer");
  private final Map<String, StringBuilder> sections = new HashMap<>();
  private final StringBuilder introduction = new StringBuilder();
  private StringBuilder current = introduction;

  SearchText(PreparedPage page) {
    for (var heading : page.headings()) {
      sections.put(heading.domId(), new StringBuilder());
    }
    visit(page.bodyNodes());
  }

  String introduction() {
    return clean(introduction);
  }

  String section(PageHeading heading) {
    return clean(Objects.requireNonNull(sections.get(heading.domId())));
  }

  /// `text` with each run of ASCII whitespace as one space, and none at the ends.
  private static String clean(StringBuilder text) {
    var out = new StringBuilder(text.length());
    var space = false;
    for (var i = 0; i < text.length(); i++) {
      var c = text.charAt(i);
      if (c == ' ' || (c >= '\t' && c <= '\r')) {
        space = true;
        continue;
      }
      if (space) {
        out.append(' ');
        space = false;
      }
      out.append(c);
    }
    return out.toString().strip();
  }

  private void visit(List<LinkedNode<String>> nodes) {
    for (var node : nodes) {
      switch (node) {
        case LinkedNode.Group<String> group -> visit(group.children());
        case LinkedNode.Text(var content) -> current.append(content);
        case LinkedNode.Special<String> ignored -> {}
        case LinkedNode.Tag<String> tag -> visit(tag);
      }
    }
  }

  private void visit(LinkedNode.Tag<String> tag) {
    var name = tag.tag().tagName();
    var attrs = tag.attributes();
    if (SKIP.contains(name)
        || attrs.containsKey("hidden")
        || attrs.containsKey("data-search-ignore")
        || "true".equals(attrs.get("aria-hidden"))) {
      return;
    }
    var id = attrs.get("id");
    if (id != null) {
      current = sections.getOrDefault(id, current);
    }
    switch (name) {
      case "h1", "h2", "h3", "h4", "h5", "h6" -> current.append(' ');
      case "span", "a", "strong", "em", "code", "b", "i", "small", "mark", "s", "sup", "sub" ->
          visit(tag.children());
      default -> {
        current.append(' ');
        visit(tag.children());
        current.append(' ');
      }
    }
  }
}
