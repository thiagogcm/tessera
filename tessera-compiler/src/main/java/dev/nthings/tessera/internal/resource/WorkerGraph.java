package dev.nthings.tessera.internal.resource;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.internal.diagnostic.DiagnosticSink;
import dev.nthings.tessera.internal.resource.ModuleFiles.Source;
import dev.nthings.tessera.internal.resource.ModuleReferences.Kind;
import dev.nthings.tessera.internal.resource.ModuleReferences.Reference;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import org.jspecify.annotations.Nullable;

/// Walk the declared entry in dependency order. No worker has the document's import map.
final class WorkerGraph {
  static final String RUNTIME =
      PageScript.fromResource("workers", WorkerGraph.class, "workers.js").module();

  /// The slot of a file whose dependencies are still being visited.
  private static final int ACTIVE = -1;

  /// A reference to the file at `slot` of the visited files.
  private record Link(Reference reference, int slot) {}

  private record Visit(Source source, List<Link> links) {}

  /// Every reachable file after its dependencies, so the entry is last.
  private final List<Visit> ordered = new ArrayList<>();

  /// The position in `ordered` of each path reached so far.
  private final Map<OutputPath, Integer> slots = new HashMap<>();

  WorkerGraph(ScriptModule worker, DiagnosticSink reporter) {
    var entry = new ModuleFiles(worker, "invalid-worker-module", reporter).entry();
    if (!ModuleFiles.script(entry.file)) {
      throw new IllegalArgumentException(
          "Worker entry must have a JavaScript content type: " + entry.file.path());
    }
    visit(entry);
  }

  /// Visits the dependencies of `source`, then adds it, and returns its slot.
  private int visit(Source source) {
    slots.put(source.file.path(), ACTIVE);
    var links = new ArrayList<Link>();
    for (var reference : ModuleReferences.of(source.text)) {
      var target = resolve(source, reference);
      if (target == null) {
        continue;
      }
      var known = slots.get(target.path());
      int slot = known == null ? visit(source.child(target)) : known;
      if (slot == ACTIVE) {
        source.report(
            reference,
            target.path().value(),
            "This reference creates a cycle in the worker.",
            "Move shared code into a dependency that does not import either caller.");
      } else {
        links.add(new Link(reference, slot));
      }
    }
    ordered.add(new Visit(source, links));
    slots.put(source.file.path(), ordered.size() - 1);
    return ordered.size() - 1;
  }

  List<Asset> files() {
    return ordered.stream().map(visit -> visit.source().file).toList();
  }

  /// Data for workers.js: the type and content of each file, in slot order. The worker creates its
  /// own object URLs in this order.
  String embedded() {
    var files = new StringJoiner(",", "[", "]");
    for (var visit : ordered) {
      var file = visit.source().file;
      // Base64 has no characters that need JSON or HTML escaping.
      var content =
          ModuleFiles.script(file)
              ? parts(visit)
              : '"' + Base64.getEncoder().encodeToString(file.content()) + '"';
      files.add("[" + Json.string(file.contentType()) + "," + content + "]");
    }
    // HTML's script data state also recognizes comments and mixed-case closing tags.
    return files.toString().replace("<", "\\u003c");
  }

  /// The source as strings interleaved with the slot numbers of earlier dependencies. Only the
  /// literal is replaced. Neither path length nor depth duplicates the module's bytes.
  private static String parts(Visit visit) {
    var source = visit.source().text;
    var parts = new StringJoiner(",", "[", "]");
    var copied = 0;
    for (var link : visit.links()) {
      parts.add(Json.string(source.substring(copied, link.reference().start())));
      parts.add(Integer.toString(link.slot()));
      copied = link.reference().end();
    }
    return parts.add(Json.string(source.substring(copied))).toString();
  }

  private static @Nullable Asset resolve(Source source, Reference reference) {
    var path = reference.specifier();
    switch (reference.kind()) {
      case IMPORT, FILE -> {
        if (path.startsWith("/") || reference.absolute()) {
          source.report(
              reference,
              null,
              "Workers require module-relative dependencies.",
              "Include the file in the worker build and reference it with a relative path.");
        } else if (reference.kind() == Kind.IMPORT && !reference.relative()) {
          source.report(
              reference,
              null,
              "A worker cannot resolve a bare import through the page's import map.",
              "Bundle the dependency or import it using a relative path such as ./lib.js.");
        } else if (path.isEmpty()
            || !path.equals(path.strip())
            || path.indexOf('%') >= 0
            || path.indexOf('\\') >= 0
            || path.indexOf('#') >= 0
            || path.indexOf('?') >= 0) {
          source.report(
              reference,
              null,
              "This URL cannot identify one worker file.",
              "Use a plain relative file path without escapes, a query or a fragment.");
        } else {
          var target = source.resolve(reference);
          if (target != null && reference.kind() == Kind.IMPORT && !ModuleFiles.script(target)) {
            source.report(
                reference,
                target.path().value(),
                "Only JavaScript modules can be imported by this worker.",
                "Load binary assets with fetch(new URL(\"./file.wasm\", import.meta.url)).");
          } else {
            return target;
          }
        }
      }
      case COMPUTED, DYNAMIC ->
          source.report(
              reference,
              null,
              "A worker dependency must be known before starting the worker.",
              "Use a static import with a literal relative path or bundle the dependency. For a"
                  + " loader generated for several hosts, write an entry that imports only its"
                  + " browser files.");
      case COMPUTED_URL, META_URL, RESOLVE ->
          source.report(
              reference,
              null,
              "This use of import.meta cannot locate a worker asset.",
              "Use a literal URL such as new URL(\"./file.wasm\", import.meta.url).");
    }
    return null;
  }
}
