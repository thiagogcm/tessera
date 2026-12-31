package dev.nthings.tessera.inspect;

import dev.nthings.tessera.diagnostic.SourceLocation.CallSite;
import dev.nthings.tessera.diagnostic.StyleReport;
import dev.nthings.tessera.document.PageScript;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// The browser's computed value and the matching author declarations at inspection time.
public record BrowserStyleReport(
    String property, String computed, List<Node> nodes, List<Token> tokens, List<String> warnings) {
  public BrowserStyleReport {
    nodes = List.copyOf(nodes);
    tokens = List.copyOf(tokens);
    warnings = List.copyOf(warnings);
  }

  /// The first node is the target. Subsequent nodes are ancestors in order of increasing distance.
  public record Node(
      String element,
      BrowserSource origin,
      String computed,
      @Nullable SizeContext sizeContext,
      List<Match> matches) {
    public Node {
      matches = List.copyOf(matches);
    }
  }

  /// Computed geometry of the parent and nearest grid or flex ancestor for a size query. These are
  /// layout clues, not proof that an ancestor imposed a constraint.
  public record SizeContext(String display, String inlineSize, String blockSize, String columns) {}

  /// One matched declaration. The first match on each node ranks highest on that node. The
  /// `property` is the inspected one, or the shorthand whose `var()` value sets it.
  public record Match(
      List<String> path,
      @Nullable String key,
      String property,
      String value,
      String priority,
      @Nullable CallSite writer) {
    public Match {
      path = List.copyOf(path);
    }
  }

  /// A whole-value var() reference. Depth indexes the node where the token was defined, or -1 when
  /// no definition was visible. Computed is read where the reference occurs.
  public record Token(String name, String computed, int depth, @Nullable Match declaration) {}

  /// A JavaScript function for Playwright's `locator.evaluate(BrowserStyleReport.script(),
  /// "color")`. Pass a CSS longhand name or custom property, then read the result with
  /// [#from(Object)]. It is for a disposable page and never part of a published one. Each node's
  /// matches are in descending author cascade order for that element. Ancestors are reported
  /// independently of inheritance.
  ///
  /// This temporarily adds private custom properties to readable author rules. Use on a test page
  /// with a light DOM. See the diagnostics guide for limitations.
  public static String script() {
    return PageScript.fromResource("browser-styles", BrowserStyleReport.class, "browser-styles.js")
        .module()
        .replace("/* Java source */", BrowserSource.reader());
  }

  /// Reads the result of [#script()].
  public static BrowserStyleReport from(Object result) {
    var map = fields(result);
    return new BrowserStyleReport(
        string(map, "property"),
        string(map, "computed"),
        list(map, "nodes").stream().map(BrowserStyleReport::node).toList(),
        list(map, "tokens").stream().map(BrowserStyleReport::token).toList(),
        strings(map, "warnings"));
  }

  private static Token token(Object value) {
    var map = fields(value);
    var declaration = map.get("declaration");
    if (!(map.get("depth") instanceof Number depth)) {
      throw new IllegalArgumentException("Missing token depth");
    }
    return new Token(
        string(map, "name"),
        string(map, "computed"),
        depth.intValue(),
        declaration == null ? null : match(declaration));
  }

  private static Node node(Object value) {
    var map = fields(value);
    var origin = BrowserSource.from(map.get("origin"));
    return new Node(
        string(map, "element"),
        origin,
        string(map, "computed"),
        size(map.get("sizeContext")),
        list(map, "matches").stream().map(BrowserStyleReport::match).toList());
  }

  private static @Nullable SizeContext size(@Nullable Object value) {
    if (value == null) {
      return null;
    }
    var map = fields(value);
    return new SizeContext(
        string(map, "display"),
        string(map, "inlineSize"),
        string(map, "blockSize"),
        string(map, "columns"));
  }

  private static Match match(Object value) {
    var map = fields(value);
    return new Match(
        strings(map, "path"),
        (String) map.get("key"),
        string(map, "property"),
        string(map, "value"),
        string(map, "priority"),
        BrowserSource.site(map.get("writer")));
  }

  private static Map<?, ?> fields(Object value) {
    if (value instanceof Map<?, ?> map) {
      return map;
    }
    throw new IllegalArgumentException("Expected the result of BrowserStyleReport.script()");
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
    for (int i = 0; i < nodes.size(); i++) {
      var node = nodes.get(i);
      if (i > 0 && node.matches().isEmpty() && node.sizeContext() == null) {
        continue;
      }
      out.append(i == 0 ? "Target " : "Ancestor +" + i + " ").append(node.element());
      var location = node.origin().location();
      if (location != null) {
        out.append(" at ").append(location);
      }
      if (i > 0) {
        out.append(" (computed ").append(node.computed()).append(')');
      }
      out.append('\n');
      var size = node.sizeContext();
      if (size != null) {
        out.append("  Layout context  ")
            .append(size.display())
            .append("  ")
            .append(size.inlineSize())
            .append(" inline × ")
            .append(size.blockSize())
            .append(" block");
        if (!size.columns().equals("none")) {
          out.append("  columns ").append(size.columns());
        }
        out.append('\n');
      }
      out.append(node.origin().toText());
      if (node.matches().isEmpty()) {
        out.append("  No direct author match.\n");
      }
      for (int rank = 0; rank < node.matches().size(); rank++) {
        var match = node.matches().get(rank);
        out.append(rank == 0 ? "  Strongest  " : "  Overridden ");
        if (!match.property().equals(property)) {
          out.append(match.property()).append(": ");
        }
        out.append(match.value());
        if (!match.priority().isEmpty()) {
          out.append(" !").append(match.priority());
        }
        out.append("  ").append(String.join(" / ", match.path())).append('\n');
        BrowserSource.append(out, "Declaration", match.writer());
      }
    }
    if (!tokens.isEmpty()) {
      out.append("\nToken references\n");
      for (var token : tokens) {
        out.append("  ")
            .append(token.name())
            .append(" = ")
            .append(token.computed().isEmpty() ? "(empty)" : token.computed());
        var declaration = token.declaration();
        if (declaration == null) {
          out.append("  no visible definition");
        } else {
          out.append("  on ")
              .append(nodes.get(token.depth()).element())
              .append("  ")
              .append(declaration.value())
              .append("  ")
              .append(String.join(" / ", declaration.path()));
        }
        out.append('\n');
      }
    }
    var related = related(authored);
    if (!related.blocks().isEmpty()) {
      out.append("\nRelated Java declarations for these keys (all placements and conditions)\n")
          .append(related.toText());
    }
    return out.toString();
  }

  /// All placements for the generated keys seen on the target and its ancestors. This includes
  /// inactive conditions, which can explain why another viewport computes a different value.
  public StyleReport related(StyleReport authored) {
    var keys = new HashSet<String>();
    for (var node : nodes) {
      for (var match : node.matches()) {
        if (match.key() != null) {
          keys.add(match.key());
        }
      }
    }
    var blocks =
        authored.forProperty(property).blocks().stream()
            .filter(block -> keys.contains(block.key()))
            .toList();
    return new StyleReport(authored.layerOrder(), blocks, authored.warnings());
  }
}
