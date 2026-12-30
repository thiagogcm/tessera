package dev.nthings.tessera.markdown;

import dev.nthings.tessera.diagnostic.ContentOrigin;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.diagnostic.SourceLocation;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.commonmark.ext.front.matter.YamlFrontMatterBlock;
import org.commonmark.ext.front.matter.YamlFrontMatterRawContent;
import org.commonmark.node.Node;
import org.jspecify.annotations.Nullable;
import org.snakeyaml.engine.v2.api.Load;
import org.snakeyaml.engine.v2.api.LoadSettings;
import org.snakeyaml.engine.v2.exceptions.MarkedYamlEngineException;
import org.snakeyaml.engine.v2.exceptions.YamlEngineException;
import org.snakeyaml.engine.v2.schema.FailsafeSchema;

/// The YAML front matter of a Markdown page, between `---` lines at the start of the source.
///
/// [#values()] holds what the built-in parser reads: top-level keys with a scalar or a list of
/// scalars, as strings. Numbers, dates and booleans stay text. For nested collections, parse
/// [#yaml()] with a YAML library.
///
/// - `yaml`: the raw YAML between the separators, or an empty string without front matter
/// - `values`: each key's values, in source order
public final class FrontMatter {
  private final String yaml;
  private final Map<String, List<String>> values;

  /// Front matter of a page that has none.
  public static final FrontMatter NONE = new FrontMatter("", Map.of());

  private static final LoadSettings SETTINGS =
      LoadSettings.builder().setSchema(new FailsafeSchema()).setAllowDuplicateKeys(false).build();

  /// Reads a YAML mapping, retaining scalar fields and flat sequences in declaration order.
  public static FrontMatter parse(String yaml) {
    var fields = new LinkedHashMap<String, List<String>>();
    try {
      var root = new Load(SETTINGS).loadFromString(yaml);
      if (root instanceof Map<?, ?> mapping) {
        mapping.forEach((key, value) -> {
          if (key instanceof String name) {
            if (value instanceof String scalar) {
              fields.put(name, List.of(scalar));
            } else if (value instanceof List<?> items
                && items.stream().allMatch(String.class::isInstance)) {
              fields.put(name, items.stream().map(String.class::cast).toList());
            }
          }
        });
      } else if (root != null) {
        throw new IllegalArgumentException("Expected a YAML mapping in front matter");
      }
    } catch (YamlEngineException error) {
      throw new IllegalArgumentException("Invalid YAML front matter: " + error.getMessage(), error);
    }
    return new FrontMatter(yaml, fields);
  }

  private FrontMatter(String yaml, Map<String, List<String>> values) {
    this.yaml = yaml;
    this.values = Collections.unmodifiableMap(values);
  }

  /// The front matter of `document`, reporting invalid YAML at its position in the source `name`.
  static FrontMatter of(Node document, String name, @Nullable ContentOrigin origin) {
    var block = document.getFirstChild();
    if (!(block instanceof YamlFrontMatterBlock)) {
      return NONE;
    }
    var yaml =
        block.getFirstChild() instanceof YamlFrontMatterRawContent raw ? raw.getContent() : "";
    try {
      return parse(yaml);
    } catch (IllegalArgumentException error) {
      // The line after the opening separator, in one-based numbers.
      var line = block.getSourceSpans().getFirst().getLineIndex() + 2;
      var column = 1;
      var message = error.getMessage();
      if (error.getCause() instanceof MarkedYamlEngineException marked) {
        message = marked.getProblem();
        var mark = marked.getProblemMark().orElse(null);
        if (mark != null) {
          line += mark.getLine();
          column += mark.getColumn();
        }
      }
      throw new MarkdownParseException(
          Diagnostic.error(
              "markdown-front-matter",
              Objects.requireNonNullElse(message, "Invalid YAML front matter"),
              "Use a YAML mapping with unique keys between the separators.",
              new Location(
                  null,
                  null,
                  List.of(),
                  "",
                  null,
                  new SourceLocation(name, line, column, null, origin)),
              null),
          error);
    }
  }

  /// The first value of `key`, or empty when the key is absent or has no value.
  public Optional<String> value(String key) {
    var list = values.get(key);
    return list == null || list.isEmpty() ? Optional.empty() : Optional.of(list.getFirst());
  }

  /// Every value of `key`, such as the items of a `tags` list, or an empty list.
  public List<String> list(String key) {
    return values.getOrDefault(key, List.of());
  }

  public String yaml() {
    return yaml;
  }

  public Map<String, List<String>> values() {
    return values;
  }
}
