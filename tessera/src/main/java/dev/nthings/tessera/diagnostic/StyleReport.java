package dev.nthings.tessera.diagnostic;

import dev.nthings.tessera.diagnostic.StyleRule.Declaration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.function.Predicate;

/// Authored styles for one page. Blocks are in layer order, then registration order. Identical
/// styles share a key but keep their separate authoring sites. Rules within a block follow CSS
/// emission order. Replacement history applies only inside a single declaration set. The browser
/// resolves competing selectors, conditions, inheritance and external styles.
public record StyleReport(String layerOrder, List<Block> blocks, List<Diagnostic> warnings) {
  public StyleReport {
    blocks = List.copyOf(blocks);
    warnings = List.copyOf(warnings);
  }

  /// One registration. For elements, `key` is the utility class without a dot. For scopes it is the
  /// `data-scope` value. The root theme uses `:root`. Document styles have a `document-` key and
  /// [Location#ROOT] as owner.
  public record Block(String layer, String key, Location owner, List<StyleRule> rules) {
    public Block {
      rules = List.copyOf(rules);
    }
  }

  /// All placements of this exact utility class, scope key or document key.
  public StyleReport forKey(String key) {
    return new StyleReport(
        layerOrder, blocks.stream().filter(b -> b.key().equals(key)).toList(), warnings);
  }

  /// Keeps declarations that write or replaced the exact CSS property, including custom properties.
  /// A covering shorthand remains visible even if it removed the property's only write.
  public StyleReport forProperty(String name) {
    return filter(write -> mentions(write, name));
  }

  /// Follows direct `var(--name)` aliases from the root theme, showing the definitions in
  /// dependency order and any local declarations of those properties. Pass a CSS custom property
  /// including its two hyphens. Expressions, fallbacks and local values are left as authored.
  public StyleReport forToken(String property) {
    if (!property.startsWith("--") || property.length() == 2) {
      throw new IllegalArgumentException(
          "Expected a CSS custom property such as --control-font-size");
    }
    // Match whole var() values against known tokens. Compound expressions stay opaque.
    var byReference = new HashMap<String, Declaration>();
    blocks.stream()
        .filter(block -> block.layer().equals("theme"))
        .flatMap(block -> block.rules().stream())
        .filter(rule -> rule.path().isEmpty())
        .flatMap(rule -> rule.declarations().stream())
        .forEach(write -> byReference.put("var(" + write.property() + ")", write));
    var names = new HashSet<String>();
    var chain = new ArrayList<Declaration>();
    var next = byReference.get("var(" + property + ")");
    while (next != null && names.add(next.property())) {
      chain.add(next);
      next = byReference.get(next.value());
    }
    names.add(property);
    var matching = filter(write -> names.contains(write.property()));
    var result = new ArrayList<Block>();
    for (var block : matching.blocks()) {
      if (block.layer().equals("theme")) {
        var rules = new ArrayList<StyleRule>();
        rules.add(new StyleRule(List.of(), chain, null));
        // Values that replace one of the chain in the dark scheme.
        block.rules().stream().filter(rule -> !rule.path().isEmpty()).forEach(rules::add);
        result.add(new Block(block.layer(), block.key(), block.owner(), rules));
      } else {
        result.add(block);
      }
    }
    return new StyleReport(layerOrder, result, warnings);
  }

  /// Only declarations that replaced earlier writes, including repeated equal values.
  public StyleReport overrides() {
    return filter(write -> !write.replaced().isEmpty());
  }

  private static boolean mentions(Declaration write, String name) {
    return write.property().equals(name)
        || write.replaced().stream().anyMatch(old -> mentions(old, name));
  }

  private StyleReport filter(Predicate<Declaration> keep) {
    var result = new ArrayList<Block>();
    for (var block : blocks) {
      var rules = new ArrayList<StyleRule>();
      for (var rule : block.rules()) {
        var matches = rule.declarations().stream().filter(keep).toList();
        if (!matches.isEmpty()) {
          rules.add(new StyleRule(rule.path(), matches, null));
        }
      }
      if (!rules.isEmpty()) {
        result.add(new Block(block.layer(), block.key(), block.owner(), rules));
      }
    }
    return new StyleReport(layerOrder, result, warnings);
  }

  /// Prints each registration with its authoring site, nested selectors and removed declarations.
  public String toText() {
    var out = new StringBuilder(layerOrder).append('\n');
    if (blocks.isEmpty()) {
      return out.append("No matching style declarations.\n").toString();
    }
    for (var block : blocks) {
      out.append('\n').append(block.layer()).append("  ").append(block.key());
      var owner = block.owner().describe();
      if (!owner.isEmpty()) {
        out.append("  ").append(owner);
      }
      out.append('\n');
      for (var rule : block.rules()) {
        if (!rule.path().isEmpty()) {
          out.append("  ").append(String.join("  /  ", rule.path())).append('\n');
        }
        if (rule.rawCss() != null) {
          out.append("    trusted CSS  ").append(rule.rawCss()).append('\n');
        }
        for (var declaration : rule.declarations()) {
          out.append("    ");
          append(out, declaration, 1);
        }
      }
    }
    return out.toString();
  }

  private static void append(StringBuilder out, Declaration write, int depth) {
    out.append(write.property()).append(": ").append(write.value());
    if (write.source() != null) {
      out.append("  at ").append(write.source());
    }
    out.append('\n');
    for (var old : write.replaced()) {
      out.append("    ").append("  ".repeat(depth));
      if (!old.property().equals(write.property())) {
        out.append("cleared ");
      } else if (old.value().equals(write.value())) {
        out.append("repeated ");
      } else {
        out.append("replaced ");
      }
      append(out, old, depth + 1);
    }
  }
}
