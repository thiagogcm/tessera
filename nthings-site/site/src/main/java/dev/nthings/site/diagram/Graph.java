package dev.nthings.site.diagram;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// Nodes and the wires between them, as a flowchart, state, class or architecture diagram names
/// them. A node belongs to at most one group.
final class Graph {
  enum Shape {
    BOX,
    DECISION,
    START,
    END,
    NOTE
  }

  static final class Node {
    final String id;
    String label;
    Shape shape;
    @Nullable String group;

    Node(String id, String label, Shape shape, @Nullable String group) {
      this.id = id;
      this.label = label;
      this.shape = shape;
      this.group = group;
    }

    List<String> lines() {
      return List.of(label.split("\n"));
    }
  }

  /// A wire. `owned` marks the end that owns the other, `fromCount` and `toCount` how many there
  /// are at each end.
  record Edge(
      String from,
      String to,
      String label,
      boolean dashed,
      boolean arrow,
      boolean owned,
      String fromCount,
      String toCount) {
    static Edge of(String from, String to, String label) {
      return new Edge(from, to, label, false, true, false, "", "");
    }
  }

  final String kind;
  final boolean horizontal;

  /// Whether the flow runs up or to the left.
  boolean reversed;

  final Map<String, Node> nodes = new LinkedHashMap<>();
  final Map<String, String> groups = new LinkedHashMap<>();
  final List<Edge> edges = new ArrayList<>();

  Graph(String kind, boolean horizontal) {
    this.kind = kind;
    this.horizontal = horizontal;
  }

  /// The node `id`, created as a box that shows its id when it is new.
  Node node(String id, @Nullable String group) {
    return nodes.computeIfAbsent(id, _ -> new Node(id, id, Shape.BOX, group));
  }
}
