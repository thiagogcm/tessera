package dev.nthings.site.diagram;

import module java.base;

import org.jspecify.annotations.Nullable;

/// Reads the part of Mermaid's syntax the documentation uses. A line it does not know fails the
/// build, so a diagram is never drawn with something missing.
final class Mermaid {
  private static final Pattern NODE =
      Pattern.compile(
          "([\\w-]+?)(?:\\[\"?(.*?)\"?]|\\{\"?(.*?)\"?}|\\(\"?(.*?)\"?\\))?(?=\\s|$|-->|-\\.->)");
  private static final Pattern LINK =
      Pattern.compile("\\s*(-->|-\\.->)\\s*(?:\\|\"?(.*?)\"?\\|)?\\s*");
  private static final Pattern STATE_LINK =
      Pattern.compile("(\\[\\*]|\\w+)\\s*-->\\s*(\\[\\*]|\\w+)\\s*(?::\\s*(.*))?");
  private static final Pattern STATE_NAME = Pattern.compile("state\\s+\"(.*)\"\\s+as\\s+(\\w+)");
  private static final Pattern STATE_NOTE =
      Pattern.compile("note (?:right|left) of (\\w+):\\s*(.*)");
  private static final Pattern RELATION =
      Pattern.compile("(\\w+)\\s*(?:\"(.*?)\")?\\s*(?:\\*--|-->|--)\\s*(?:\"(.*?)\")?\\s*(\\w+)");
  private static final Pattern SERVICE =
      Pattern.compile("service\\s+(\\w+)\\(\\w+\\)\\[\"?(.*?)\"?](?:\\s+in\\s+(\\w+))?");
  private static final Pattern GROUP = Pattern.compile("group\\s+(\\w+)\\(\\w+\\)\\[\"?(.*?)\"?]");
  private static final Pattern PORTS =
      Pattern.compile("(\\w+):[LRTB]\\s*(-->|--)\\s*[LRTB]:(\\w+)");
  private static final Pattern MESSAGE =
      Pattern.compile("(\\w+)\\s*(-->>|->>)\\s*(\\w+)\\s*:\\s*(.*)");
  private static final Pattern PARTICIPANT =
      Pattern.compile("(?:participant|actor)\\s+(\\w+)(?:\\s+as\\s+(.*))?");
  private static final Pattern OVER = Pattern.compile("Note over (\\w+)(?:,\\s*(\\w+))?:\\s*(.*)");

  private Mermaid() {}

  /// The lines of `source` without comments and indentation.
  private static List<String> lines(String source) {
    return source
        .lines()
        .map(String::strip)
        .filter(line -> !line.isEmpty() && !line.startsWith("%%"))
        .toList();
  }

  static boolean isSequence(String source) {
    return lines(source).getFirst().equals("sequenceDiagram");
  }

  static Graph graph(String source) {
    var lines = lines(source);
    var head = lines.getFirst().split("\\s+");
    var body = lines.subList(1, lines.size());
    return switch (head[0]) {
      case "flowchart", "graph" -> flowchart(body, head.length > 1 ? head[1] : "TB");
      case "stateDiagram-v2", "stateDiagram" -> states(body);
      case "classDiagram" -> classes(body);
      case "architecture-beta" -> architecture(body);
      default -> throw new IllegalArgumentException("Unknown diagram: " + head[0]);
    };
  }

  private static IllegalArgumentException unknown(String line) {
    return new IllegalArgumentException("Unknown diagram line: " + line);
  }

  private static String text(String label) {
    return label.replaceAll("<br\\s*/?>", "\n").replace("->", "\u2192").strip();
  }

  private static Graph flowchart(List<String> lines, String direction) {
    var graph = new Graph("Flowchart", direction.equals("LR") || direction.equals("RL"));
    graph.reversed = direction.equals("BT") || direction.equals("RL");
    var open = new ArrayDeque<String>();
    for (var line : lines) {
      if (line.startsWith("subgraph ")) {
        var group = NODE.matcher(line.substring(9));
        if (!group.lookingAt()) {
          throw unknown(line);
        }
        open.push(group.group(1));
        graph.groups.put(
            group.group(1), text(group.group(2) == null ? group.group(1) : group.group(2)));
        continue;
      }
      if (line.equals("end")) {
        open.pop();
        continue;
      }
      var at = 0;
      String from = null;
      var link = LINK.matcher(line);
      var label = "";
      var dashed = false;
      while (at < line.length()) {
        var node = NODE.matcher(line).region(at, line.length());
        if (!node.lookingAt()) {
          throw unknown(line);
        }
        var id = flowNode(graph, node, open.peek());
        if (from != null) {
          graph.edges.add(new Graph.Edge(from, id, text(label), dashed, true, "", ""));
        }
        from = id;
        at = node.end();
        if (at < line.length()) {
          if (!link.region(at, line.length()).lookingAt()) {
            throw unknown(line);
          }
          dashed = link.group(1).equals("-.->");
          label = link.group(2) == null ? "" : link.group(2);
          at = link.end();
        }
      }
    }
    return graph;
  }

  private static String flowNode(Graph graph, Matcher found, @Nullable String group) {
    var node = graph.node(found.group(1), group);
    var box = found.group(2) != null ? found.group(2) : found.group(4);
    if (box != null) {
      node.label = text(box);
    } else if (found.group(3) != null) {
      node.label = text(found.group(3));
      node.shape = Graph.Shape.DECISION;
    }
    if (node.group == null) {
      node.group = group;
    }
    return node.id;
  }

  private static Graph states(List<String> lines) {
    var graph = new Graph("State diagram", false);
    for (var line : lines) {
      var name = STATE_NAME.matcher(line);
      var link = STATE_LINK.matcher(line);
      var note = STATE_NOTE.matcher(line);
      if (name.matches()) {
        graph.node(name.group(2), null).label = name.group(1);
      } else if (link.matches()) {
        var from = link.group(1).equals("[*]") ? "start" : link.group(1);
        var to = link.group(2).equals("[*]") ? "end" : link.group(2);
        if (from.equals("start")) {
          graph.node(from, null).shape = Graph.Shape.START;
        }
        graph.node(from, null);
        if (to.equals("end")) {
          graph.node(to, null).shape = Graph.Shape.END;
        }
        graph.node(to, null);
        graph.edges.add(Graph.Edge.of(from, to, link.group(3) == null ? "" : text(link.group(3))));
      } else if (note.matches()) {
        var id = "note-" + note.group(1);
        var node = graph.node(id, null);
        node.label = text(note.group(2));
        node.shape = Graph.Shape.NOTE;
        graph.edges.add(new Graph.Edge(note.group(1), id, "", true, false, "", ""));
      } else {
        throw unknown(line);
      }
    }
    return graph;
  }

  private static Graph classes(List<String> lines) {
    var graph = new Graph("Class diagram", false);
    for (var line : lines) {
      var relation = RELATION.matcher(line);
      if (line.matches("class \\w+")) {
        graph.node(line.substring(6), null);
      } else if (relation.matches()) {
        var from = graph.node(relation.group(1), null).id;
        var to = graph.node(relation.group(4), null).id;
        graph.edges.add(
            new Graph.Edge(
                from, to, "", false, true, count(relation.group(2)), count(relation.group(3))));
      } else {
        throw unknown(line);
      }
    }
    return graph;
  }

  private static String count(@Nullable String text) {
    return text == null ? "" : text.replace("0..*", "0..n");
  }

  private static Graph architecture(List<String> lines) {
    var graph = new Graph("Architecture diagram", true);
    for (var line : lines) {
      var group = GROUP.matcher(line);
      var service = SERVICE.matcher(line);
      var ports = PORTS.matcher(line);
      if (group.matches()) {
        graph.groups.put(group.group(1), group.group(2));
      } else if (service.matches()) {
        graph.node(service.group(1), service.group(3)).label = service.group(2);
      } else if (ports.matches()) {
        graph.edges.add(
            new Graph.Edge(
                ports.group(1), ports.group(3), "", false, ports.group(2).equals("-->"), "", ""));
      } else {
        throw unknown(line);
      }
    }
    return graph;
  }

  /// One step of a sequence, from top to bottom.
  sealed interface Step {
    /// `text` sent between two participants, by index.
    record Message(int from, int to, String text, boolean reply) implements Step {}

    /// A remark across participants `first` to `last`.
    record Note(int first, int last, String text) implements Step {}

    /// The start of steps that depend on `text`, up to the matching [BlockEnd].
    record Block(BlockKind kind, String text) implements Step {
      /// What the drawing says above the steps, such as `Repeat: Until settled`.
      String caption() {
        return kind.label + ": " + text;
      }
    }

    record BlockEnd() implements Step {}
  }

  /// How the text of a block applies to its steps.
  enum BlockKind {
    LOOP("Repeat"),
    OPTIONAL("If");

    private final String label;

    BlockKind(String label) {
      this.label = label;
    }
  }

  record Sequence(List<String> participants, List<Step> steps) {}

  static Sequence sequence(String source) {
    var ids = new ArrayList<String>();
    var names = new ArrayList<String>();
    var steps = new ArrayList<Step>();
    for (var line : lines(source).stream().skip(1).toList()) {
      var participant = PARTICIPANT.matcher(line);
      var message = MESSAGE.matcher(line);
      var note = OVER.matcher(line);
      if (participant.matches()) {
        ids.add(participant.group(1));
        names.add(participant.group(2) == null ? participant.group(1) : participant.group(2));
      } else if (message.matches()) {
        steps.add(
            new Step.Message(
                index(ids, names, message.group(1)),
                index(ids, names, message.group(3)),
                text(message.group(4)),
                message.group(2).equals("-->>")));
      } else if (note.matches()) {
        var first = index(ids, names, note.group(1));
        steps.add(
            new Step.Note(
                first,
                note.group(2) == null ? first : index(ids, names, note.group(2)),
                text(note.group(3))));
      } else if (line.startsWith("loop ")) {
        steps.add(new Step.Block(BlockKind.LOOP, line.substring(5)));
      } else if (line.startsWith("opt ")) {
        steps.add(new Step.Block(BlockKind.OPTIONAL, line.substring(4)));
      } else if (line.equals("end")) {
        steps.add(new Step.BlockEnd());
      } else {
        throw unknown(line);
      }
    }
    return new Sequence(names, steps);
  }

  private static int index(List<String> ids, List<String> names, String id) {
    if (!ids.contains(id)) {
      ids.add(id);
      names.add(id);
    }
    return ids.indexOf(id);
  }
}
