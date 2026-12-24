package dev.nthings.tessera.compiler;

import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.internal.foundation.Fnv1a64;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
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

  /// The distinct modules `scripts` import, in first-import order.
  static Set<ScriptModule> imported(Collection<PageScript> scripts) {
    var modules = new LinkedHashSet<ScriptModule>();
    scripts.forEach(script -> modules.addAll(script.imports()));
    return modules;
  }

  /// The JSON import map for the modules `scripts` import, or null when they import none.
  /// `specifiers` gives the entries of each module.
  static @Nullable String importMap(
      Collection<PageScript> scripts, Map<ScriptModule, Map<String, String>> specifiers) {
    var modules = imported(scripts);
    if (modules.isEmpty()) {
      return null;
    }
    var imports = new StringJoiner(",", "{\"imports\":{", "}}");
    for (var module : modules) {
      Objects.requireNonNull(specifiers.get(module), module.name())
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
