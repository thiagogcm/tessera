package dev.nthings.tessera.cli;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import com.microsoft.playwright.Locator;
import dev.nthings.tessera.inspect.BrowserSource;
import org.jspecify.annotations.Nullable;

/// Keep Playwright's computed names and states, including nested roles and plain text nodes. Both
/// output formats describe the same observation.
record AccessibilityReport(JsonArray tree, @Nullable String source, BrowserSource origin) {
  static AccessibilityReport read(Locator target, Locator.AriaSnapshotJSONOptions options) {
    var tree = JsonParser.parseString(target.ariaSnapshotJSON(options)).getAsJsonArray();
    var origin = BrowserSource.from(target.evaluate(BrowserSource.script()));
    return new AccessibilityReport(tree, origin.location(), origin);
  }

  String toText() {
    var text = new StringBuilder();
    text.append(origin.toText());
    if (tree.isEmpty()) {
      text.append("  No accessible content\n");
    }
    append(text, tree, "  ");
    return text.toString();
  }

  private static void append(StringBuilder text, JsonArray nodes, String indent) {
    for (var item : nodes) {
      text.append(indent);
      if (item.isJsonPrimitive()) {
        text.append(item).append('\n');
        continue;
      }
      var node = item.getAsJsonObject();
      text.append(node.get("role").getAsString());
      if (node.has("name")) {
        text.append(' ').append(node.get("name"));
      }
      for (var entry : node.entrySet()) {
        switch (entry.getKey()) {
          case "role", "name", "children" -> {}
          default -> text.append(' ').append(entry.getKey()).append('=').append(entry.getValue());
        }
      }
      text.append('\n');
      if (node.has("children")) {
        append(text, node.getAsJsonArray("children"), indent + "  ");
      }
    }
  }
}
