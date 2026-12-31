package dev.nthings.tessera.internal.resource;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.internal.diagnostic.DiagnosticSink;
import dev.nthings.tessera.internal.resource.ModuleReferences.Reference;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/// Resolves references against the importing file, remembering the path from the entry for errors.
final class ModuleFiles {
  private static final Pattern LINE_BREAK = Pattern.compile("\\r\\n|[\\r\\n\\x{2028}\\x{2029}]");
  private static final Pattern CONTROL = Pattern.compile("\\p{Cc}|\\R");

  private final String name;
  private final String entry;
  private final String rule;
  private final Map<String, Asset> files = new HashMap<>();
  private final DiagnosticSink reporter;

  ModuleFiles(ScriptModule module, String rule, DiagnosticSink reporter) {
    this.name = module.name();
    this.entry = module.entry();
    this.rule = rule;
    this.reporter = reporter;
    module.files().forEach(file -> files.put(file.path().value(), file));
  }

  Source entry() {
    return new Source(Objects.requireNonNull(files.get(entry)), null);
  }

  static boolean script(Asset file) {
    var type = file.contentType();
    var parameter = type.indexOf(';');
    var mime = parameter < 0 ? type : type.substring(0, parameter).strip();
    return mime.equalsIgnoreCase("text/javascript")
        || mime.equalsIgnoreCase("application/javascript");
  }

  final class Source {
    private final @Nullable Source parent;
    private int @Nullable [] lines;
    final Asset file;
    final String text;

    private Source(Asset file, @Nullable Source parent) {
      this.file = file;
      this.parent = parent;
      text = script(file) ? file.textContent() : "";
    }

    Source child(Asset target) {
      return new Source(target, this);
    }

    @Nullable Asset resolve(Reference reference) {
      var path = resolvePath(file.path().value(), unescaped(reference.specifier()));
      if (path == null) {
        report(
            reference,
            null,
            "The path leaves the module root.",
            "Move the file inside the module and adjust the path relative to its importer.");
        return null;
      }
      var target = files.get(path);
      if (target == null) {
        report(
            reference,
            path,
            "The referenced file is missing.",
            "Include "
                + excerpt(path, 0, path.length())
                + " in the module or correct the path relative to its importer.");
      }
      return target;
    }

    void report(Reference reference, @Nullable String target, String problem, String fix) {
      var chain = new ArrayDeque<String>();
      if (target != null) {
        chain.add(excerpt(target, 1, target.length()));
      }
      for (Source at = this; at != null; at = at.parent) {
        chain.addFirst(at.file.path().value().substring(1));
      }
      var source = location(reference.start());
      var excerpt = excerpt(text, reference.start(), reference.end());
      reporter.report(
          new Location(null, null, List.of(), "", null, source),
          rule,
          problem + " " + excerpt + "\n  " + String.join(" → ", chain),
          fix);
    }

    private SourceLocation location(int offset) {
      // Build this index only for a file that fails. Offsets and columns count UTF-16 code units.
      if (lines == null) {
        lines = LINE_BREAK.matcher(text).results().mapToInt(match -> match.end()).toArray();
      }
      var index = Arrays.binarySearch(lines, offset);
      var breaks = index < 0 ? -index - 1 : index + 1;
      var start = breaks == 0 ? 0 : lines[breaks - 1];
      return SourceLocation.diagnostic(name + file.path(), breaks + 1, offset - start + 1);
    }
  }

  private static String excerpt(String text, int start, int end) {
    var limit = Math.min(start + 120, end);
    if (limit < end && Character.isHighSurrogate(text.charAt(limit - 1))) {
      limit--;
    }
    return CONTROL.matcher(text.substring(start, limit)).replaceAll(" ") + (limit < end ? "…" : "");
  }

  /// `specifier` as the file path it names. A malformed escape stays as written, as in a browser.
  private static String unescaped(String specifier) {
    try {
      // This decoder is for form data, where a plus sign is a space.
      return URLDecoder.decode(specifier.replace("+", "%2B"), StandardCharsets.UTF_8);
    } catch (IllegalArgumentException malformed) {
      return specifier;
    }
  }

  /// A path above the module root is distinct from a missing file.
  private static @Nullable String resolvePath(String from, String specifier) {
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
            return null;
          }
        }
        default -> segments.add(segment);
      }
    }
    // A final dot segment denotes a directory even when the base name matches a file.
    if (!segments.isEmpty() && (path.endsWith("/.") || path.endsWith("/.."))) {
      segments.add("");
    }
    return "/" + String.join("/", segments);
  }
}
