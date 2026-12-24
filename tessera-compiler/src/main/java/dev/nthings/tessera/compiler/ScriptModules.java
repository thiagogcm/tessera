package dev.nthings.tessera.compiler;

import dev.nthings.tessera.core.Diagnostic;
import dev.nthings.tessera.core.Location;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.internal.foundation.Fnv1a64;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.StringJoiner;
import org.jspecify.annotations.Nullable;

/// Collects the vendored [ScriptModule]s that page scripts import, and writes the import map that
/// resolves their names.
final class ScriptModules {
  private ScriptModules() {}

  /// Hash the whole tree so a change to a lazy chunk also invalidates its importers.
  static String directory(String base, ScriptModule module) {
    var hash = Fnv1a64.updateText(Fnv1a64.OFFSET_BASIS, module.name());
    for (var file : module.files()) {
      hash = Fnv1a64.updateText(hash, file.path().value());
      hash = Fnv1a64.updateText(hash, file.contentType());
      var bytes = file.contentView();
      hash = Fnv1a64.updateInt(hash, bytes.length);
      for (var value : bytes) {
        hash = Fnv1a64.updateByte(hash, value);
      }
    }
    return base
        + "/modules/"
        + Fnv1a64.sanitizeIdentifier(module.name())
        + "-"
        + Fnv1a64.toBase36Hash(hash);
  }

  /// The modules `scripts` import, each name once, in first-import order.
  static List<ScriptModule> imported(Iterable<PageScript> scripts) {
    var byName = new LinkedHashMap<String, ScriptModule>();
    for (var script : scripts) {
      for (var module : script.imports()) {
        byName.putIfAbsent(module.name(), module);
      }
    }
    return List.copyOf(byName.values());
  }

  /// Reports each name that `scripts` bind to more than one source.
  static List<Diagnostic> conflicts(Iterable<PageScript> scripts) {
    var byName = new LinkedHashMap<String, ScriptModule>();
    var owners = new LinkedHashMap<String, String>();
    var reported = new LinkedHashMap<String, Diagnostic>();
    for (var script : scripts) {
      for (var module : script.imports()) {
        var first = byName.putIfAbsent(module.name(), module);
        owners.putIfAbsent(module.name(), script.id());
        if (first != null && !first.equals(module) && !reported.containsKey(module.name())) {
          reported.put(
              module.name(),
              new Diagnostic(
                  "script-module-conflict",
                  "Script module \""
                      + module.name()
                      + "\" is declared with different sources (page scripts \""
                      + owners.get(module.name())
                      + "\" and \""
                      + script.id()
                      + "\")",
                  "Import one source under each module name, or give the other module its own name.",
                  Location.ROOT));
        }
      }
    }
    return List.copyOf(reported.values());
  }

  /// The JSON import map for the modules `scripts` import, or null when they import none.
  /// `specifiers` gives the entries of each module by its name.
  static @Nullable String importMap(
      Iterable<PageScript> scripts, Map<String, Map<String, String>> specifiers) {
    var modules = imported(scripts);
    if (modules.isEmpty()) {
      return null;
    }
    var imports = new StringJoiner(",", "{\"imports\":{", "}}");
    for (var module : modules) {
      Objects.requireNonNull(specifiers.get(module.name()), module.name())
          .forEach((specifier, url) ->
              imports.add(
                  '"'
                      + SiteArtifacts.escapeJson(specifier)
                      + "\":\""
                      + SiteArtifacts.escapeJson(url)
                      + '"'));
    }
    return imports.toString();
  }

  /// The CSP source allowing the inline script whose text is `script`.
  static String cspHash(String script) {
    try {
      var digest =
          MessageDigest.getInstance("SHA-256").digest(script.getBytes(StandardCharsets.UTF_8));
      return "'sha256-" + Base64.getEncoder().encodeToString(digest) + "'";
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
