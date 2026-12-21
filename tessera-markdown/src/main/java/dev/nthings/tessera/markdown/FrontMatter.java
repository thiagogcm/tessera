package dev.nthings.tessera.markdown;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.snakeyaml.engine.v2.api.Load;
import org.snakeyaml.engine.v2.api.LoadSettings;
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
    var copy = new LinkedHashMap<String, List<String>>();
    values.forEach((key, list) -> copy.put(key, List.copyOf(list)));
    values = Collections.unmodifiableMap(copy);
    this.yaml = Objects.requireNonNull(yaml);
    this.values = Objects.requireNonNull(values);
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

  @Override
  public boolean equals(@Nullable Object other) {
    return this == other
        || (other instanceof FrontMatter that
            && Objects.equals(yaml, that.yaml)
            && Objects.equals(values, that.values));
  }

  @Override
  public int hashCode() {
    return Objects.hash(yaml, values);
  }
}
