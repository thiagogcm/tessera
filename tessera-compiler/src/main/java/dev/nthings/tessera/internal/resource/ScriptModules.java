package dev.nthings.tessera.internal.resource;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.internal.foundation.Fnv1a64;
import dev.nthings.tessera.internal.foundation.Identifiers;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.StringJoiner;
import org.jspecify.annotations.Nullable;

/// Collects the vendored [ScriptModule]s that page scripts import, and writes the import map that
/// resolves their names.
final class ScriptModules {
  private ScriptModules() {}

  /// Hash the whole tree so a change to a lazy chunk also invalidates its importers.
  static String directory(String base, String name, Collection<Asset> files) {
    var hash = Fnv1a64.updateText(Fnv1a64.OFFSET_BASIS, name);
    for (var file : files) {
      hash = Fnv1a64.updateText(hash, file.path().value());
      hash = Fnv1a64.updateText(hash, file.contentType());
      var bytes = file.content();
      hash = Fnv1a64.updateInt(hash, bytes.length);
      for (var value : bytes) {
        hash = Fnv1a64.updateByte(hash, value);
      }
    }
    return base + "/" + Identifiers.sanitize(name) + "-" + Fnv1a64.toBase36Hash(hash);
  }

  /// The distinct modules `scripts` import, in first-import order.
  static Set<ScriptModule> imported(Collection<PageScript> scripts) {
    var modules = new LinkedHashSet<ScriptModule>();
    scripts.forEach(script -> modules.addAll(script.imports()));
    return modules;
  }

  /// The JSON import map for the modules `scripts` import, or null when they import none.
  /// `specifiers` gives the entries of each module.
  static @Nullable String importMap(
      Collection<PageScript> scripts,
      Map<ScriptModule, Map<String, String>> specifiers,
      @Nullable String workerRuntime) {
    var modules = imported(scripts);
    if (modules.isEmpty() && workerRuntime == null) {
      return null;
    }
    var imports = new StringJoiner(",", "{\"imports\":{", "}}");
    if (workerRuntime != null) {
      imports.add("\"tessera:workers\":" + Json.string(workerRuntime));
    }
    for (var module : modules) {
      Objects.requireNonNull(specifiers.get(module), module.name())
          .forEach(
              (specifier, url) -> imports.add(Json.string(specifier) + ":" + Json.string(url)));
    }
    return imports.toString();
  }
}
