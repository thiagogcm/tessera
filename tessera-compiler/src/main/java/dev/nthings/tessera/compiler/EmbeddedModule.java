package dev.nthings.tessera.compiler;

import dev.nthings.tessera.core.Location;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.internal.view.DiagnosticSink;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/// Turns the files of a vendored [ScriptModule] into `data:` URLs that an import map resolves, so
/// one document holds them all. A `data:` URL cannot be the base of a relative path, so each
/// relative import becomes a name of its own in the map, and each `new URL("file",
/// import.meta.url)` names the file's own `data:` URL.
final class EmbeddedModule {
  /// The scheme naming the files other than the entry; it only appears in the import map.
  private static final String SCHEME = "tessera-module:";

  private static final Pattern ABSOLUTE = Pattern.compile("[A-Za-z][A-Za-z0-9+.-]*:.*");

  private final ScriptModule module;
  private final Map<String, Asset> files;
  private final DiagnosticSink reporter;
  private final Map<String, String> specifiers = new LinkedHashMap<>();
  private final ArrayDeque<Asset> pending = new ArrayDeque<>();

  private EmbeddedModule(ScriptModule module, DiagnosticSink reporter) {
    this.module = module;
    this.reporter = reporter;
    this.files =
        module.files().stream()
            .collect(Collectors.toMap(file -> file.path().value(), Function.identity()));
  }

  /// The import map entries of `module`: its name, then each file its imports reach. Reports
  /// `unembeddable-module` for a file the module names in a way that cannot be resolved here.
  static Map<String, String> specifiers(ScriptModule module, DiagnosticSink reporter) {
    var embedded = new EmbeddedModule(module, reporter);
    embedded.specifier(Objects.requireNonNull(embedded.files.get(module.entry())));
    for (Asset next; (next = embedded.pending.poll()) != null; ) {
      embedded.specifiers.put(embedded.name(next.path().value()), embedded.embed(next));
    }
    return embedded.specifiers;
  }

  private String name(String path) {
    return path.equals(module.entry()) ? module.name() : SCHEME + module.name() + path;
  }

  /// The name that resolves `file`, which is embedded once.
  private String specifier(Asset file) {
    var name = name(file.path().value());
    if (specifiers.putIfAbsent(name, "") == null) {
      pending.add(file);
    }
    return name;
  }

  private String embed(Asset file) {
    if (!script(file)) {
      return dataUrl(file.contentType(), file.contentView());
    }
    var source = file.textContent();
    var out = new StringBuilder(source.length());
    var copied = 0;
    for (var reference : ModuleReferences.of(source)) {
      var literal = reference.specifier();
      var local =
          switch (reference.kind()) {
            case COMPUTED -> {
              report(file, "computes the path of a file it loads, which only exists at run time");
              yield false;
            }
            case IMPORT ->
                literal.startsWith("./") || literal.startsWith("../") || literal.startsWith("/");
            case FILE -> !ABSOLUTE.matcher(literal).matches();
          };
      if (!local) {
        continue;
      }
      var target = files.get(resolve(file, literal));
      if (target == null) {
        report(file, "names \"" + literal + "\", which is not one of the module's files");
        continue;
      }
      var replacement =
          reference.kind() == ModuleReferences.Kind.IMPORT ? specifier(target) : standalone(target);
      out.append(source, copied, reference.start())
          .append('"')
          .append(SiteArtifacts.escapeJson(replacement))
          .append('"');
      copied = reference.end();
    }
    out.append(source, copied, source.length());
    return dataUrl(file.contentType(), out.toString().getBytes(StandardCharsets.UTF_8));
  }

  /// The URL of a file loaded on its own, such as a worker or an image. The page's import map does
  /// not apply inside a worker, so a script loaded this way cannot name other files.
  private String standalone(Asset file) {
    if (script(file)
        && ModuleReferences.of(file.textContent()).stream()
            .anyMatch(reference -> !ABSOLUTE.matcher(reference.specifier()).matches())) {
      report(file, "is loaded by URL and loads other files, which its own document must resolve");
    }
    return dataUrl(file.contentType(), file.contentView());
  }

  private static boolean script(Asset file) {
    return file.contentType().startsWith("text/javascript");
  }

  /// `specifier` against the directory of `file`; a path above the module's root names no file.
  private static String resolve(Asset file, String specifier) {
    var from = file.path().value();
    var segments = new ArrayDeque<String>();
    var path =
        specifier.startsWith("/")
            ? specifier
            : from.substring(0, from.lastIndexOf('/') + 1) + specifier;
    for (var segment : path.substring(1).split("/", -1)) {
      switch (segment) {
        case "." -> {}
        case ".." -> {
          if (segments.pollLast() == null) {
            return "";
          }
        }
        default -> segments.add(segment);
      }
    }
    return "/" + String.join("/", segments);
  }

  private static String dataUrl(String contentType, byte[] content) {
    return "data:"
        + contentType.replace(" ", "")
        + ";base64,"
        + Base64.getEncoder().encodeToString(content);
  }

  private void report(Asset file, String problem) {
    reporter.report(
        Location.ROOT,
        "unembeddable-module",
        "File " + file.path() + " of script module \"" + module.name() + "\" " + problem,
        "Name each file with a literal, as in import(\"./file.js\") or new URL(\"./file.bin\","
            + " import.meta.url), or compile with OutputMode.external(assetBase).");
  }
}
