package dev.nthings.tessera.css;

import dev.nthings.tessera.diagnostic.StyleRule;
import dev.nthings.tessera.diagnostic.StyleRule.Declaration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// Reads the same walk as the hash and text sinks, including empty-rule elision and query order.
final class InspectionSink extends CssSink {
  private final StyleHistory history;
  private final List<StyleRule> rules = new ArrayList<>();
  private final List<String> path = new ArrayList<>();
  private final List<Declaration> group = new ArrayList<>();
  private @Nullable Declarations owner;

  InspectionSink(StyleHistory history) {
    this.history = history;
  }

  @Override
  void enter(Declarations style) {
    owner = style;
  }

  @Override
  void writeDeclaration(String name, String value) {
    group.add(history.read(Objects.requireNonNull(owner), name, value));
  }

  @Override
  void writeOpen(String prelude) {
    finish();
    path.add(prelude);
  }

  @Override
  void writeClose() {
    finish();
    path.removeLast();
  }

  @Override
  void writeRules(String css) {
    finish();
    rules.add(new StyleRule(path, List.of(), css));
  }

  private void finish() {
    if (!group.isEmpty()) {
      rules.add(new StyleRule(path, group, null));
      group.clear();
    }
  }

  List<StyleRule> snapshot() {
    finish();
    return List.copyOf(rules);
  }
}
