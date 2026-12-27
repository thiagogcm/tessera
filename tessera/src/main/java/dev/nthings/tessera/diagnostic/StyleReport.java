package dev.nthings.tessera.diagnostic;

import dev.nthings.tessera.diagnostic.StyleRule.Declaration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/// Authored styles for one page. Blocks are in layer order, then registration order. Identical
/// styles share a key but keep their separate authoring sites. Rules within a block follow CSS
/// emission order. Replacement history applies only inside a single declaration set. The browser
/// resolves competing selectors, conditions, inheritance and external styles.
public record StyleReport(String layerOrder, List<Block> blocks) {
  public StyleReport {
    blocks = List.copyOf(blocks);
  }

  /// One registration. For elements, `key` is the utility class without a dot. For scopes it is the
  /// `data-scope` value. Document styles have a `document-` key and [Location#ROOT] as owner.
  public record Block(String layer, String key, Location owner, List<StyleRule> rules) {
    public Block {
      rules = List.copyOf(rules);
    }
  }

  /// All placements of this exact utility class, scope key or document key.
  public StyleReport forKey(String key) {
    return new StyleReport(layerOrder, blocks.stream().filter(b -> b.key().equals(key)).toList());
  }

  /// Keeps declarations that write or replaced the exact CSS property, including custom properties.
  /// A covering shorthand remains visible even if it removed the property's only write.
  public StyleReport forProperty(String name) {
    return filter(write -> mentions(write, name));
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
    return new StyleReport(layerOrder, result);
  }
}
