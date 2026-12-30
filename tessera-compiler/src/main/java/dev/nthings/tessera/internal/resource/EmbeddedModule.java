package dev.nthings.tessera.internal.resource;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.internal.engine.DiagnosticSink;
import dev.nthings.tessera.internal.resource.ModuleFiles.Source;
import dev.nthings.tessera.internal.resource.ModuleReferences.Kind;
import dev.nthings.tessera.internal.resource.ModuleReferences.Reference;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/// Turns a vendored module into a page import map. Relative imports become names and `new
/// URL("file", import.meta.url)` names the file's own data URL.
final class EmbeddedModule {
  private static final Pattern ABSOLUTE = Pattern.compile("[A-Za-z][A-Za-z0-9+.-]*:.*");

  private final ScriptModule module;
  private final Map<String, String> specifiers = new LinkedHashMap<>();
  private final Map<String, String> urls = new HashMap<>();
  private final ArrayDeque<Source> pending = new ArrayDeque<>();

  private EmbeddedModule(ScriptModule module) {
    this.module = module;
  }

  static Map<String, String> specifiers(ScriptModule module, DiagnosticSink reporter) {
    var embedded = new EmbeddedModule(module);
    embedded.enqueue(
        module.name(), new ModuleFiles(module, "unembeddable-module", reporter).entry());
    for (Source next; (next = embedded.pending.poll()) != null; ) {
      embedded.specifiers.put(embedded.name(next.file), embedded.embed(next));
    }
    return embedded.specifiers;
  }

  private String name(Asset file) {
    var path = file.path().value();
    return path.equals(module.entry()) ? module.name() : "tessera-module:" + module.name() + path;
  }

  private void enqueue(String name, Source source) {
    specifiers.put(name, "");
    pending.add(source);
  }

  private String specifier(Source from, Asset file) {
    var name = name(file);
    if (!specifiers.containsKey(name)) {
      enqueue(name, from.child(file));
    }
    return name;
  }

  private String embed(Source source) {
    if (!ModuleFiles.script(source.file)) {
      return dataUrl(source.file.contentType(), source.file.content());
    }
    var out = new StringBuilder(source.text.length());
    var copied = 0;
    for (var reference : ModuleReferences.of(source.text)) {
      if (!local(source, reference)) {
        continue;
      }
      var target = source.resolve(reference);
      if (target == null) {
        continue;
      }
      var replacement =
          reference.kind() == Kind.FILE
              ? urls.computeIfAbsent(
                  target.path().value(), ignored -> standalone(source.child(target)))
              : specifier(source, target);
      out.append(source.text, copied, reference.start()).append(Json.string(replacement));
      copied = reference.end();
    }
    out.append(source.text, copied, source.text.length());
    return dataUrl(source.file.contentType(), out.toString().getBytes(StandardCharsets.UTF_8));
  }

  /// A URL might be read as data, loaded as a module, or passed to a worker. It has no guaranteed
  /// access to the page's import map and a data URL cannot resolve relative paths.
  private static String standalone(Source source) {
    for (var reference : ModuleReferences.of(source.text)) {
      if (local(source, reference)) {
        var target = source.resolve(reference);
        if (target != null) {
          source.report(
              reference,
              target.path().value(),
              "A script loaded by URL cannot resolve this relative dependency from a data URL.",
              "Bundle the script into one file or publish these files with OutputMode.external(assetBase).");
        }
      } else if ((reference.kind() == Kind.IMPORT || reference.kind() == Kind.DYNAMIC)
          && !ABSOLUTE.matcher(reference.specifier()).matches()) {
        source.report(
            reference,
            null,
            "A script loaded by URL cannot rely on the page's import map.",
            "Bundle the dependency into the script or import the script as a page module.");
      }
    }
    return dataUrl(source.file.contentType(), source.file.content());
  }

  private static boolean local(Source source, Reference reference) {
    var literal = reference.specifier();
    switch (reference.kind()) {
      case IMPORT, DYNAMIC -> {
        return literal.startsWith("./") || literal.startsWith("../") || literal.startsWith("/");
      }
      case FILE -> {
        return !ABSOLUTE.matcher(literal).matches();
      }
      case COMPUTED ->
          source.report(
              reference,
              null,
              "Inline output cannot determine a computed import.",
              "Choose between literal imports such as import(\"./file.js\").");
      case COMPUTED_URL ->
          source.report(
              reference,
              null,
              "Inline output cannot determine a computed file URL.",
              "Name each asset with a literal such as new URL(\"./file.bin\", import.meta.url).");
      case RESOLVE ->
          source.report(
              reference,
              null,
              "Inline output cannot evaluate import.meta.resolve.",
              "Import the module directly or use new URL(\"./file.bin\", import.meta.url) for a local file.");
      case META_URL ->
          source.report(
              reference,
              null,
              "Inline output has no original module URL.",
              "Use import.meta.url only as the base of new URL(\"./file.bin\", import.meta.url).");
    }
    return false;
  }

  private static String dataUrl(String contentType, byte[] content) {
    return "data:"
        + contentType.replace(" ", "")
        + ";base64,"
        + Base64.getEncoder().encodeToString(content);
  }
}
