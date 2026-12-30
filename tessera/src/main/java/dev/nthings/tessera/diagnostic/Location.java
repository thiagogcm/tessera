package dev.nthings.tessera.diagnostic;

import java.io.Serializable;
import java.util.List;
import java.util.StringJoiner;
import org.jspecify.annotations.Nullable;

/// Where an element, component or site diagnostic occurred. Page and route context are optional.
public record Location(
    @Nullable String route,
    @Nullable String page,
    List<String> components,
    String tag,
    @Nullable String domId,
    @Nullable SourceLocation source)
    implements Serializable {
  /// The top level of an expansion.
  public static final Location ROOT = new Location(null, null, List.of(), "", null, null);

  public Location {
    components = List.copyOf(components);
  }

  /// The route, page, component path, element and source, omitting absent context.
  public String describe() {
    var head = new StringJoiner(", ");
    if (route != null) {
      head.add("Route \"" + route + "\"");
    }
    if (page != null) {
      head.add("page \"" + page + "\"");
    }
    var content = source == null ? null : source.contentOrigin();
    if (content != null) {
      head.add("origin \"" + content.name() + "\"");
    }
    var parts = new StringJoiner(" > ");
    if (head.length() > 0) {
      parts.add(head.toString());
    }
    components.forEach(parts::add);
    if (!tag.isEmpty()) {
      parts.add("<" + tag + (domId == null ? "" : " id=\"" + domId + "\"") + ">");
    }
    if (source == null) {
      return parts.toString();
    }
    return parts.length() == 0 ? source.toString() : parts + " (" + source + ")";
  }
}
