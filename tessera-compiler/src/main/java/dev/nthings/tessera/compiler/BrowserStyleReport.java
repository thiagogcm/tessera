package dev.nthings.tessera.compiler;

import dev.nthings.tessera.diagnostic.StyleReport;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// The browser's computed value and the matching author declarations at inspection time.
public record BrowserStyleReport(
    String property, String computed, List<Node> nodes, List<String> warnings) {
  public BrowserStyleReport {
    nodes = List.copyOf(nodes);
    warnings = List.copyOf(warnings);
  }

  /// The first node is the target. Subsequent nodes are ancestors in order of increasing distance.
  public record Node(
      String element, @Nullable String source, String computed, List<Match> matches) {
    public Node {
      matches = List.copyOf(matches);
    }
  }

  /// One matched declaration. The first match on each node ranks highest on that node.
  public record Match(List<String> path, @Nullable String key, String value, String priority) {
    public Match {
      path = List.copyOf(path);
    }
  }

  /// Reads the map returned by Playwright's `locator.evaluate(BrowserStyles.script(), property)`.
  public static BrowserStyleReport from(Object result) {
    var map = fields(result);
    return new BrowserStyleReport(
        string(map, "property"), string(map, "computed"),
        list(map, "nodes").stream().map(BrowserStyleReport::node).toList(),
            strings(map, "warnings"));
  }

  private static Node node(Object value) {
    var map = fields(value);
    return new Node(
        string(map, "element"),
        (String) map.get("source"),
        string(map, "computed"),
        list(map, "matches").stream().map(BrowserStyleReport::match).toList());
  }

  private static Match match(Object value) {
    var map = fields(value);
    return new Match(
        strings(map, "path"),
        (String) map.get("key"),
        string(map, "value"),
        string(map, "priority"));
  }

  private static Map<?, ?> fields(Object value) {
    if (value instanceof Map<?, ?> map) {
      return map;
    }
    throw new IllegalArgumentException("Expected the result of BrowserStyles.script()");
  }

  private static String string(Map<?, ?> map, String name) {
    if (map.get(name) instanceof String text) {
      return text;
    }
    throw new IllegalArgumentException("Missing browser style field " + name);
  }

  private static List<?> list(Map<?, ?> map, String name) {
    if (map.get(name) instanceof List<?> items) {
      return items;
    }
    throw new IllegalArgumentException("Missing browser style list " + name);
  }

  private static List<String> strings(Map<?, ?> map, String name) {
    return list(map, name).stream().map(String.class::cast).toList();
  }

  /// Lists active declarations first, then the Java placements for their generated keys. A shared
  /// key can have multiple placements and inactive branches.
  public String toText(StyleReport authored) {
    var out =
        new StringBuilder("Computed ").append(property).append(": ").append(computed).append('\n');
    warnings.forEach(warning -> out.append("Warning: ").append(warning).append('\n'));
    var keys = new HashSet<String>();
    for (int i = 0; i < nodes.size(); i++) {
      var node = nodes.get(i);
      if (i > 0 && node.matches().isEmpty()) {
        continue;
      }
      out.append(i == 0 ? "Target " : "Ancestor +" + i + " ").append(node.element());
      if (node.source() != null) {
        out.append(" at ").append(node.source());
      }
      if (i > 0) {
        out.append(" (computed ").append(node.computed()).append(')');
      }
      out.append('\n');
      if (node.matches().isEmpty()) {
        out.append("  No direct author match.\n");
      }
      for (int rank = 0; rank < node.matches().size(); rank++) {
        var match = node.matches().get(rank);
        if (match.key() != null) {
          keys.add(match.key());
        }
        out.append(rank == 0 ? "  Strongest  " : "  Overridden ").append(match.value());
        if (!match.priority().isEmpty()) {
          out.append(" !").append(match.priority());
        }
        out.append("  ").append(String.join(" / ", match.path())).append('\n');
      }
    }
    var related =
        authored.forProperty(property).blocks().stream()
            .filter(block -> keys.contains(block.key()))
            .toList();
    if (!related.isEmpty()) {
      out.append("\nRelated Java declarations for these keys (all placements and conditions)\n")
          .append(new StyleReport(authored.layerOrder(), related).toText());
    }
    return out.toString();
  }
}
